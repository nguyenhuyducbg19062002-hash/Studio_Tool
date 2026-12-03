const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('path');
const os = require('os');
const { GenerationQueue } = require('./generationQueue');
const debug = require('./adminDebug');
const tick = () => new Promise(r => setImmediate(r));

test('500 active jobs across 50 accounts; capacity, errors and queued work recover', async t => {
    const q = new GenerationQueue(path.join(os.tmpdir(), 'missing-load-' + Date.now()));
    t.after(() => clearInterval(q.reloadTimer));
    let release;
    const gate = new Promise(resolve => { release = resolve; });
    const accounts = Array.from({ length: 50 }, (_, i) => 'account-' + i);
    const starts = [];
    const jobs = Array.from({ length: 650 }, (_, i) => q.run('video', async a => {
        starts.push(a); await gate; if (i % 17 === 0) throw new Error('simulated failure'); return i;
    }, () => {}, { accounts, receivedAtMs: i }).catch(e => e.message));
    await tick();
    assert.equal(q.active.video, 60);
    assert.equal(q.pending.video.length, 590);
    assert.equal(starts.length, 60);
    assert.ok([...q.accountActive.video.values()].every(n => n <= 10));
    q.validate({ image: 120, video: 60 });
    assert.equal(q.perAccount.video, 20, 'global changes must preserve account protection');
    release();
    const results = await Promise.all(jobs); await tick();
    assert.equal(starts.length, 650);
    assert.equal(results.filter(v => v === 'simulated failure').length, 39);
    assert.equal(q.active.video, 0); assert.equal(q.accountActive.video.size, 0);
    q.maxPending = 0;
    await assert.rejects(q.run('video', () => {}), /GENERATION_QUEUE_FULL/);
    await assert.rejects(q.run('invalid', () => {}), /INVALID_GENERATION_KIND/);
});

test('debug events redact credentials, retain bounded history and signal missed events', () => {
    const s = debug.redact('Authorization: Bearer TOPSECRET\nCookie: SAPISID=COOKIESECRET; other=OTHERSECRET\nhttps://user:pass@proxy.test\napi_key=KEYSECRET');
    for (const secret of ['TOPSECRET', 'COOKIESECRET', 'OTHERSECRET', 'user:pass', 'KEYSECRET']) assert.ok(!s.includes(secret), secret);
    for (let i = 0; i < 5100; i++) debug.record('test ' + i);
    const d = debug.read(1);
    assert.equal(d.events.length, 5000); assert.equal(d.truncated, true);
    assert.equal(debug.read(d.cursor).events.length, 0);
});

test('captcha pump bounds browser batches and discards queued work after Stop', async () => {
    const Fetcher = require('./seleniumTokenFetcher');
    const f = new Fetcher(); f.driver = {}; f.isReady = true; f.sleep = async () => {};
    const batches = [];
    f._fetchBatch = async actions => { batches.push(actions.length); return actions.map(() => 'x'.repeat(60)); };
    const previous = process.env.FLOW_CAPTCHA_BATCH_SIZE;
    delete process.env.FLOW_CAPTCHA_BATCH_SIZE;
    try {
        const tokens = await Promise.all(Array.from({ length: 100 }, () => f.getCaptchaToken()));
        assert.equal(tokens.length, 100); assert.ok(batches.every(n => n <= 4));
        const control = require('./flowControl');
        const stale = f.getCaptchaToken(); control.stop(); control.reset();
        assert.equal(await stale, null);
    } finally {
        if (previous === undefined) delete process.env.FLOW_CAPTCHA_BATCH_SIZE; else process.env.FLOW_CAPTCHA_BATCH_SIZE = previous;
    }
});

test('admin API requires key and returns safe queue/runtime snapshots', async t => {
    const express = require('express');
    const app = express();
    const q = new GenerationQueue(path.join(os.tmpdir(), 'missing-debug-' + Date.now()));
    debug.install(app, { queue: q, metrics: {}, getFetcher: () => ({ isReady: true, lastError: 'token=HIDDEN' }) });
    const server = app.listen(0, '127.0.0.1');
    await new Promise(r => server.once('listening', r));
    t.after(() => { clearInterval(q.reloadTimer); server.close(); server.closeAllConnections(); });
    const url = `http://127.0.0.1:${server.address().port}/api/admin/debug`;
    assert.equal((await fetch(url)).status, 401);
    const r = await fetch(url, { headers: { 'X-API-Key': require('./apiAuth').readKey() } });
    assert.equal(r.status, 200);
    const d = await r.json();
    assert.equal(d.queue.limits.video, 60); assert.equal(d.captcha.ready, true);
    assert.ok(!d.captcha.lastError.includes('HIDDEN'));
    assert.equal(r.headers.get('cache-control'), 'no-store');
});
