const test = require('node:test');
const assert = require('node:assert/strict');
const Pool = require('./captchaBrowserPool');
const tick = () => new Promise(r => setImmediate(r));
function setup() {
    let load = 0, starts = 0;
    const fetchers = [];
    const pool = new Pool({ getBrowserCount: () => 0, getLoad: () => load, createFetcher: () => {
        const f = { isReady: false, active: 0, calls: 0, max: 0, driver: null, gates: [],
            async initBrowser() { starts++; this.isReady = true; this.driver = {}; return true; },
            getCaptchaToken() { this.active++; this.calls++; this.max = Math.max(this.max, this.active); return new Promise(resolve => this.gates.push(() => { this.active--; resolve('x'.repeat(60)); })); },
            async clearAndReload() { this.sessionVersion = (this.sessionVersion || 0) + 1; return true; },
            async close() { this.isReady = false; this.driver = null; this.gates.splice(0).forEach(r => r()); }
        }; fetchers.push(f); return f;
    } });
    return { pool, fetchers, setLoad: value => { load = value; }, starts: () => starts };
}
test('60 stays one Chrome; 61 scales once to three and distributes backlog', async t => {
    const s = setup(); t.after(() => s.pool.close());
    s.setLoad(60); assert.equal(await s.pool.initBrowser(), true); assert.equal(s.starts(), 1);
    const jobs = Array.from({ length: 60 }, () => s.pool.getCaptchaToken());
    await tick(); assert.equal(s.fetchers[0].calls, 4);
    s.setLoad(61);
    await Promise.all(Array.from({ length: 30 }, () => s.pool.ensureCapacity()));
    await tick(); assert.equal(s.starts(), 3); assert.equal(s.pool.snapshot().ready, 3);
    assert.ok(s.fetchers.every(f => f.calls === 4));
    for (let i = 0; i < 20; i++) { s.fetchers.forEach(f => f.gates.splice(0).forEach(r => r())); await tick(); }
    assert.equal((await Promise.all(jobs)).filter(Boolean).length, 60);
    assert.ok(s.fetchers.every(f => f.max <= 4));
    s.setLoad(0); await s.pool.ensureCapacity(); assert.equal(s.starts(), 3);
});
test('failed extra Chrome does not block healthy workers and startup retries are throttled', async t => {
    const s = setup(); t.after(() => s.pool.close()); await s.pool.initBrowser();
    const create = s.pool.createFetcher;
    s.pool.createFetcher = () => { const f = create(); f.initBrowser = async () => { throw new Error('Chrome unavailable'); }; return f; };
    s.setLoad(100); await s.pool.ensureCapacity();
    assert.equal(s.pool.isReady, true); assert.equal(s.pool.snapshot().ready, 1);
    assert.ok(s.pool.retryAt > Date.now());
    const job = s.pool.getCaptchaToken(); await tick(); s.fetchers[0].gates.shift()();
    assert.equal((await job).length, 60);
});
test('health check restarts only the closed Chrome and preserves healthy peers', async t => {
    const s = setup(); t.after(() => s.pool.close()); s.setLoad(61); await s.pool.initBrowser();
    for (const f of s.fetchers) f.driver.getWindowHandle = async () => 'window';
    const peers = [s.fetchers[1].driver, s.fetchers[2].driver];
    s.fetchers[0].driver.getWindowHandle = async () => { throw new Error('closed'); };
    assert.equal(await s.pool.ensureHealthy(), true);
    assert.equal(s.starts(), 4);
    assert.equal(s.fetchers[1].driver, peers[0]); assert.equal(s.fetchers[2].driver, peers[1]);
});
test('captcha timing is associated with the originating job even across shared workers', async t => {
    const s = setup(); t.after(() => s.pool.close()); s.setLoad(61); await s.pool.initBrowser();
    const trace = require('./jobDiagnostics');
    const firstId = trace.create('video', { jobId: 'pool-timing-A' }), secondId = trace.create('video', { jobId: 'pool-timing-B' });
    const a = trace.run(firstId, () => s.pool.getCaptchaToken());
    const b = trace.run(secondId, () => s.pool.getCaptchaToken());
    await tick(); s.fetchers.forEach(f => f.gates.splice(0).forEach(r => r())); await Promise.all([a, b]); await tick();
    for (const id of [firstId, secondId]) {
        const entry = trace.get(id).captcha[0]; assert.equal(entry.stage, 'captcha-browser'); assert.equal(entry.success, true);
        assert.ok(entry.waitMs >= 0); assert.ok(entry.fetchMs >= 0); assert.ok(entry.worker >= 1);
        trace.finish(id, { success: true });
    }
    assert.equal(s.pool.stats.succeeded, 2); assert.equal(s.pool.stats.samples, 2);
});
test('closing pool closes every Chrome and resolves queued and active requests', async () => {
    const s = setup(); s.setLoad(500); await s.pool.initBrowser();
    const jobs = Array.from({ length: 50 }, () => s.pool.getCaptchaToken()); await tick();
    await s.pool.close();
    assert.ok(s.fetchers.every(f => !f.driver));
    assert.ok((await Promise.all(jobs)).every(t => t === null));
    await s.pool.ensureCapacity(); assert.equal(s.starts(), 3);
});
test('resetting one Chrome does not change global generation or invalidate another worker token', async t => {
    const s = setup(); t.after(() => s.pool.close()); s.setLoad(61); await s.pool.initBrowser();
    const generation = require('./captchaGeneration'); const before = generation.current();
    const jobs = Array.from({ length: 8 }, () => s.pool.getCaptchaToken()); await tick();
    await s.fetchers[0].clearAndReload(); assert.equal(generation.current(), before);
    s.fetchers[1].gates.splice(0).forEach(r => r()); await tick();
    assert.ok((await Promise.all(jobs.slice(4))).every(Boolean));
    for (let i = 0; i < 4; i++) { s.fetchers.forEach(f => f.gates.splice(0).forEach(r => r())); await tick(); }
    await Promise.all(jobs);
});
