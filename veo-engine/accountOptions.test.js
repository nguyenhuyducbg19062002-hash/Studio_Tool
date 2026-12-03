const test = require('node:test'), assert = require('node:assert/strict');
const fs = require('fs'), os = require('os'), path = require('path'), vm = require('vm');
const policy = require('./creditPolicy'), durations = require('./public/videoDurations');
test('Ultra credit lock allows only Banana and real zero-credit Veo; relaxed Omi/spoofed modes cannot bypass', () => {
    const locked = { type: 'ultra', creditLocked: true };
    for (const imageModel of ['banana-pro', 'banana-2-lite', 'banana-2.1', 'banana-lite', 'banana-2']) assert.equal(policy.blocked(locked, '/generate-image-pro', { imageModel }), false);
    assert.equal(policy.blocked(locked, '/generate-video', { videoModel: 'veo_3_1_t2v_lite_low_priority' }), false);
    assert.equal(policy.blocked(locked, '/generate-video', { videoModel: 'veo_3_lite', relaxed: true }), false);
    for (const [endpoint, data] of [
        ['/generate-video', { videoModel: 'omi', relaxed: true }], ['/generate-video', { videoModel: 'veo_3_lite' }],
        ['/generate-video', { videoModel: 'veo_3_1_t2v_lite_low_priority_omi' }],
        ['/generate-video', { mode: 'text-to-image', imageModel: 'banana-pro' }],
        ['/generate-vids', { mode: 'text-to-image', imageModel: 'banana-pro' }],
        ['/api/v1/generate', { videoModel: 'vids', mode: 'text-to-image' }],
        ['/upscale-pro-image', {}], ['/upscale-video', {}]
    ]) assert.equal(policy.blocked(locked, endpoint, data), true, endpoint + JSON.stringify(data));
    assert.equal(policy.blocked({ type: 'ultra', creditLocked: false }, '/generate-video', { videoModel: 'omi' }), false);
    const error = policy.error('test'); assert.equal(error.code, 900); assert.equal(error.permanent, true);
});
test('HTTP rejects locked paid models with business code 900 before execution and routes mixed multi to unlocked accounts', async t => {
    const express = require('express'), app = express();
    const profiles = { locked: { type: 'ultra', creditLocked: true }, open: { type: 'ultra' } };
    let executed = 0;
    app.use(express.json()); app.use(policy.middleware(() => profiles));
    app.post('*', (req, res) => { executed++; res.json({ success: true, accounts: req.body.accounts }); });
    const server = app.listen(0, '127.0.0.1'); await new Promise(r => server.once('listening', r));
    t.after(() => { server.close(); server.closeAllConnections(); });
    const base = `http://127.0.0.1:${server.address().port}`;
    const post = async (url, body) => fetch(base + url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
    const blocked = await post('/generate-video?acc=locked', { videoModel: 'omi', relaxed: true });
    assert.equal(blocked.status, 403); assert.equal((await blocked.json()).errorCode, 900); assert.equal(executed, 0);
    const background = await post('/api/generation-jobs', { endpoint: '/generate-video', acc: 'locked', data: { videoModel: 'veo_3_lite' } });
    assert.equal((await background.json()).code, 900); assert.equal(executed, 0);
    const mixed = await post('/api/v1/generate', { tier: 'ultra', accounts: ['locked', 'open'], mode: 'text-to-video', videoModel: 'omi' });
    assert.deepEqual((await mixed.json()).accounts, ['open']);
    const free = await post('/generate-video?acc=locked', { videoModel: 'veo_3_1_t2v_lite_low_priority' }); assert.equal(free.status, 200);
    delete profiles.open;
    const allLocked = await post('/api/v1/generate', { tier: 'ultra', account: 'auto', mode: 'text-to-video', videoModel: 'omi' });
    assert.equal((await allLocked.json()).code, 900);
});
test('manual Chrome count persists independently of app thread changes and opens exact configured count', async t => {
    const { AppConcurrency } = require('./appConcurrency'), Pool = require('./captchaBrowserPool');
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'chrome-config-'));
    t.after(() => { for (const f of fs.readdirSync(dir)) fs.unlinkSync(path.join(dir, f)); fs.rmdirSync(dir); });
    const config = new AppConcurrency(path.join(dir, 'config.json')); config.save(500, 5); config.save(50);
    assert.equal(new AppConcurrency(config.file).browserCount(), 5); assert.throws(() => config.save(50, 11));
    let starts = 0;
    const pool = new Pool({ browserCount: config.browserCount(), getLoad: () => 500, createFetcher: () => ({ async initBrowser() { starts++; this.isReady = true; this.driver = {}; return true; }, async close() { this.isReady = false; } }) });
    t.after(() => pool.close()); await pool.initBrowser(); assert.equal(starts, 5); assert.equal(pool.target, 5);
});
function mockLogic({ lockAfterFirst = false } = {}) {
    const requests = [], trims = [], profile = { type: 'ultra', creditLocked: false };
    const metrics = { taskSeq: 0, inflight: 0, inflightByAcc: {}, ok: 0, fail: 0 };
    const utils = { logDebug() {}, METRICS: metrics, getAccountType: () => 'ultra', getAccounts: () => ({ test: profile }),
        getFlowSession: async () => ({ project_id: 'project' }), getCaptchaTokenFromService: async () => 'x'.repeat(60),
        executeFlowRpc: async (account, rpc, payload) => {
            const resolved = typeof payload === 'function' ? await payload('x'.repeat(60)) : payload;
            if (rpc === 'YhhmEf') { requests.push(JSON.parse(resolved)); if (lockAfterFirst) profile.creditLocked = true; return [null, null, null, [['22222222-2222-4222-8222-222222222222']]]; }
            if (rpc === 'as29s') return 'https://flow-content.google/video/result.mp4';
            return [];
        }
    };
    const module = { exports: {} };
    vm.runInNewContext(fs.readFileSync(path.join(__dirname, 'logic.js'), 'utf8'), { module, console, Buffer, setTimeout, clearTimeout,
        require: name => name === './utils' ? utils : name === './flowControl' ? { assertRunning() {}, sleep: async () => {} } : name === './creditPolicy' ? { assertAllowed(a, endpoint, data) { if (policy.blocked(profile, endpoint, data)) throw policy.error(a); } } : name === './videoTrim' ? { async trim(url, seconds) { trims.push(seconds); return { url: '/trimmed', downloadUrl: '/trimmed' }; } } : require(name)
    });
    const generate = (model, duration, count = 1) => module.exports.generateVideoLogic('test prompt', '16:9', '', 'test', null, null, null, null, count, false, null, null, false, model, duration);
    return { generate, requests, trims };
}
test('Omi native duration keys and original URLs; unverified Veo short requests never submit', async () => {
    for (const seconds of durations.omiSeconds) {
        const m = mockLogic(), result = await m.generate('omi', seconds);
        assert.equal(m.requests[0][0][0][1], `macaron_cookie_t2v_${seconds}s`);
        assert.equal(result.media[0].videoDurationSeconds, seconds);
        assert.equal(result.media[0].url, 'https://flow-content.google/video/result.mp4');
        assert.equal(result.media[0].durationMode, 'native'); assert.deepEqual(m.trims, []);
    }
    for (const seconds of [4, 6]) {
        const m = mockLogic();
        await assert.rejects(m.generate('veo_3_lite', seconds), e => e.code === 'NATIVE_DURATION_UNAVAILABLE');
        assert.equal(m.requests.length, 0); assert.deepEqual(m.trims, []);
    }
    const m = mockLogic(), result = await m.generate('veo_3_lite', 8);
    assert.equal(result.media[0].url, 'https://flow-content.google/video/result.mp4');
    assert.deepEqual(m.trims, []);
    assert.throws(() => durations.plan('veo_3_lite', 10)); assert.throws(() => durations.plan('omi', 6, true));
});

test('lock activated during a count>1 job blocks the next paid generation RPC', async () => {
    const m = mockLogic({ lockAfterFirst: true });
    await assert.rejects(m.generate('veo_3_lite', 8, 2), error => error.code === 900);
    assert.equal(m.requests.length, 1);
});

test('experimental Veo 4s sends exact key with original URL and preserves Ultra credit lock', async () => {
    const m = mockLogic(), result = await m.generate('veo_3_1_t2v_lite_4s', 8);
    assert.equal(m.requests[0][0][0][1], 'veo_3_1_t2v_lite_4s');
    assert.equal(result.media[0].requestedDurationSeconds, 4);
    assert.equal(result.media[0].durationMode, 'experimental-native');
    assert.equal(result.media[0].videoDurationSeconds, undefined);
    assert.equal(result.media[0].url, 'https://flow-content.google/video/result.mp4');
    assert.deepEqual(m.trims, []);
    assert.equal(policy.blocked({ type: 'ultra', creditLocked: true }, '/generate-video', { videoModel: 'veo_3_1_t2v_lite_4s', relaxed: true }), true);
});
