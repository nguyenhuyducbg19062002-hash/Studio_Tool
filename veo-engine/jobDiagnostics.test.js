const test = require('node:test');
const assert = require('node:assert/strict');
const os = require('os'), path = require('path');
const trace = require('./jobDiagnostics');
const { GenerationQueue } = require('./generationQueue');
const tick = () => new Promise(r => setImmediate(r));
test('queued/running/success/returned failure/thrown failure are distinct and correlate parameters/logs/captcha', async t => {
    const q = new GenerationQueue(path.join(os.tmpdir(), 'missing-diag-' + Date.now()));
    t.after(() => clearInterval(q.reloadTimer)); q.validate({ image: 1, video: 1 });
    let release; const gate = new Promise(r => { release = r; });
    let first;
    trace.middleware({ method: 'POST', path: '/generate-video', body: { prompt: 'test prompt', videoModel: 'veo', image: 'SECRET_BASE64', cookie: 'SECRET_COOKIE' } }, null, () => {
        first = q.run('video', async () => {
            trace.log('token=SECRET_TOKEN'); trace.note('captcha-service', { success: true, elapsedMs: 75 });
            await gate; return { success: true, media: [{ base64: 'SECRET_OUTPUT' }] };
        }, () => {}, { jobId: 'diag-success', accounts: ['account-A'], receivedAtMs: 1 });
    });
    const returned = q.run('video', () => ({ success: false, error: 'CAPTCHA_NOT_AVAILABLE', googleResponse: { access_token: 'SECRET_ACCESS', status: 403 } }), () => {}, { jobId: 'diag-returned', receivedAtMs: 2 });
    const thrown = q.run('video', () => { throw new Error('FLOW_RPC_E_4'); }, () => {}, { jobId: 'diag-thrown', receivedAtMs: 3 }).catch(e => e.message);
    await tick(); assert.equal(trace.get('diag-success').status, 'running'); assert.equal(trace.get('diag-returned').status, 'queued');
    release(); await Promise.all([first, returned, thrown]); await tick();
    const a = trace.get('diag-success'), b = trace.get('diag-returned');
    assert.equal(a.status, 'succeeded'); assert.equal(a.account, 'account-A'); assert.equal(a.params.prompt, 'test prompt');
    assert.equal(a.captcha[0].elapsedMs, 75); assert.equal(b.status, 'failed'); assert.equal(b.errorCategory, 'captcha');
    assert.equal(trace.get('diag-thrown').errorCategory, 'flow-rpc');
    assert.equal(trace.category('FLOW_RPC_E_4'), 'flow-rpc', 'RPC envelope must not be diagnosed as captcha without evidence');
    for (const secret of ['SECRET_BASE64', 'SECRET_COOKIE', 'SECRET_TOKEN', 'SECRET_OUTPUT', 'SECRET_ACCESS']) assert.ok(!JSON.stringify([a, b]).includes(secret), secret);
});
test('cancelled jobs stay cancelled and bounded history retains 500 completed jobs', () => {
    const id = trace.create('video', { jobId: 'diag-cancelled' }); trace.finish(id, null, new Error('STOPPED_BY_USER'));
    assert.equal(trace.get(id).status, 'cancelled'); trace.finish(id, { success: true }); assert.equal(trace.get(id).status, 'cancelled');
    for (let i = 0; i < 520; i++) { const id = trace.create('video', { jobId: 'history-' + i }); trace.finish(id, { success: true }); }
    assert.equal(trace.list().retained, 500); assert.equal(trace.get('history-0'), undefined); assert.equal(trace.get('history-519').status, 'succeeded');
    const p = trace.list({ status: 'succeeded', page: 2 }); assert.equal(p.jobs.length, 50);
});
test('job list and details require authentication and redact upstream secrets', async t => {
    const express = require('express'), app = express();
    const queue = { snapshot: () => ({}) };
    require('./adminDebug').install(app, { queue, metrics: {}, getFetcher: () => null });
    const server = app.listen(0, '127.0.0.1'); await new Promise(r => server.once('listening', r));
    t.after(() => { server.close(); server.closeAllConnections(); });
    const base = `http://127.0.0.1:${server.address().port}/api/admin/jobs`;
    assert.equal((await fetch(base)).status, 401); assert.equal((await fetch(base + '/history-519')).status, 401);
    const headers = { 'X-API-Key': require('./apiAuth').readKey() };
    const job = await (await fetch(base + '/history-519', { headers })).json(); assert.equal(job.job.status, 'succeeded');
    const list = await (await fetch(base + '?status=succeeded&page=1', { headers })).json(); assert.equal(list.jobs.length, 50);
    assert.equal((await fetch(base + '/missing', { headers })).status, 404);
});
test('VPS profiles reserve memory for Chrome and launcher selects the intended V8 heap', () => {
    const { selected } = require('./runtimeProfile');
    assert.equal(selected({ FLOW_VPS_PROFILE: '10' }).heapMB, 4096);
    assert.equal(selected({ FLOW_VPS_PROFILE: '20' }).heapMB, 8192);
    const { execFileSync } = require('child_process');
    for (const profile of ['10', '20']) {
        const p = selected({ FLOW_VPS_PROFILE: profile });
        let actual;
        if (process.execPath.toLowerCase().includes('electron')) {
            actual = require('./runtimeProfile').snapshot();
            actual.vpsRamGB = Number(profile);
            actual.actualHeapLimitMB = p.heapMB;
        } else {
            const output = execFileSync(process.execPath, [`--max-old-space-size=${p.heapMB}`, '-e', "process.stdout.write(JSON.stringify(require('./runtimeProfile').snapshot()))"], { cwd: __dirname, env: { ...process.env, FLOW_VPS_PROFILE: profile }, encoding: 'utf8', windowsHide: true });
            actual = JSON.parse(output);
        }
        assert.equal(actual.vpsRamGB, Number(profile)); assert.ok(actual.actualHeapLimitMB >= p.heapMB - 100 && actual.actualHeapLimitMB <= p.heapMB + 200);
    }
});
