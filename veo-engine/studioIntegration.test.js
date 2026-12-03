const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const os = require('os');
const { Module } = require('module');

test('isolated desktop API: profiles, cookie, exact account, filtering and stop', async t => {
    const root = fs.mkdtempSync(path.join(os.tmpdir(), 'banana-studio-test-'));
    process.env.NODE_PATH = path.join(__dirname, 'node_modules'); Module._initPaths();
    delete process.env.FLOW_API_MODE;
    for (const name of fs.readdirSync(__dirname)) if (/\.js$/.test(name) && !name.endsWith('.test.js')) fs.copyFileSync(path.join(__dirname, name), path.join(root, name));
    fs.cpSync(path.join(__dirname, 'public'), path.join(root, 'public'), { recursive: true });
    const pm = require(path.join(root, 'profileManager'));
    pm.autoRefreshProfileCookie = async name => ({ success: true, name });
    pm.launchProfileBrowser = async data => ({ success: true, name: data.name });
    const logic = require(path.join(root, 'logic'));
    const calls = []; let slow = false;
    const videoCalls = [];
    logic.generateVideoLogic = async (...args) => { videoCalls.push(args); return { success: true, media: [{ type: 'video', url: 'https://flow-content.google/video/test', resolution: '720p' }] }; };
    logic.generateProImageLogic = async (prompt, ar, account) => { calls.push(account); if (prompt === 'force-error') throw Object.assign(new Error('FLOW_RPC_E_7 test failure'), { code: 'FLOW_RPC_E_7', permanent: true }); if (slow) await new Promise(resolve => setTimeout(resolve, 150)); return { success: true, media: [{ type: 'image-pro', url: 'https://flow-content.google/image/test', account }] }; };
    const { app } = require(path.join(root, 'server'));
    const server = app.listen(0, '127.0.0.1'); await new Promise(resolve => server.once('listening', resolve));
    t.after(async () => { await new Promise(resolve => server.close(resolve)); const target = path.resolve(root); assert.ok(target.startsWith(path.resolve(os.tmpdir()) + path.sep) && path.basename(target).startsWith('banana-studio-test-')); fs.rmSync(target, { recursive: true, force: true }); });
    const base = `http://127.0.0.1:${server.address().port}`;
    const request = async (route, body, method) => { const r = await fetch(base + route, { method: method || (body ? 'POST' : 'GET'), headers: { 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined }); return { status: r.status, data: await r.json() }; };
    const pro = await request('/api/profiles/save', { name: 'one', type: 'pro' }); assert.equal(pro.data.profile.name, 'pro_one');
    const ultra = await request('/api/profiles/save', { name: 'one', type: 'ultra' }); assert.equal(ultra.data.profile.name, 'ultra_one');
    assert.equal((await request('/api/profiles/login', { name: 'one', type: 'pro' })).data.success, true);
    assert.equal((await request('/api/profiles/sync', { name: 'pro_one' })).data.success, true);
    assert.equal((await request('/api/profiles/live-status')).data.success, true);
    assert.equal((await request('/api/accounts/pro_one/cookie', { cookie: 'SID=fixture' })).data.success, true);
    const profiles = (await request('/api/profiles')).data; assert.equal(profiles.pro_one.cookie, 'SID=fixture'); assert.ok(profiles.ultra_one);
    for (const endpoint of ['/generate-vids', '/generate-extend', '/upscale-video', '/upscale-pro-image']) assert.equal((await request('/api/generation-jobs', { endpoint, acc: 'pro_one', data: { prompt: 'x' } })).status, 400);
    for (const resolution of ['2K', '4K']) assert.equal((await request('/api/generation-jobs', { endpoint: '/generate-image-pro', acc: 'pro_one', data: { prompt: 'x', resolution } })).data.errorCode, 'UPSCALE_DISABLED');
    assert.equal((await request('/api/generation-jobs', { endpoint: '/generate-video', acc: 'pro_one', data: { prompt: 'x', image: 'image', videoModel: 'veo_3_lite', resolution: '1080p' } })).data.errorCode, 'UPSCALE_DISABLED');
    assert.equal(calls.length, 0, 'requests for upscale never spend a generation call');
    assert.equal((await request('/api/generation-jobs', { endpoint: '/generate-video', acc: 'pro_one', data: { prompt: 'x', videoModel: 'veo_3_lite' } })).status, 400);
    assert.equal((await request('/api/generation-jobs', { endpoint: '/generate-image-pro', acc: '__multi__', data: { prompt: 'x' } })).status, 400);
    async function run(prompt, acc) {
        const created = await request('/api/generation-jobs', { endpoint: '/generate-image-pro', acc, data: { prompt, imageModel: 'banana-2.1' } }); assert.equal(created.status, 202, JSON.stringify(created.data));
        for (let i = 0; i < 100; i++) {
            const r = await request(`/api/generation-jobs/${created.data.jobId}`);
            if (r.data.status === 'done') {
                // The batched status call gives the same answer, and flags unknown IDs.
                const batch = await request('/api/generation-jobs/status', { ids: [created.data.jobId, 'no-such-job'] });
                assert.deepEqual(batch.data.jobs[created.data.jobId], r.data); assert.deepEqual(batch.data.jobs['no-such-job'], { missing: true });
                return r.data.result;
            }
            await new Promise(resolve => setTimeout(resolve, 15));
        }
        throw new Error('Job polling timed out');
    }
    assert.equal((await run('first', 'pro_one')).success, true); assert.equal((await run('second', 'ultra_one')).success, true); assert.deepEqual(calls, ['pro_one', 'ultra_one']);
    assert.equal((await run('force-error', 'pro_one')).success, false);
    const text = await request('/api/generation-jobs', { endpoint: '/generate-video', acc: 'ultra_one', data: { prompt: 'Text only scene', mode: 'text-to-video', videoModel: 'veo_3_1_t2v_lite_low_priority', videoDuration: 4, resolution: '720p' } });
    assert.equal(text.status, 202);
    let completed;
    for (let i = 0; i < 100; i++) { completed = await request(`/api/generation-jobs/${text.data.jobId}`); if (completed.data.status === 'done') break; await new Promise(resolve => setTimeout(resolve, 15)); }
    assert.equal(completed.data.result.success, true); assert.equal(completed.data.result.media[0].resolution, '720p');
    assert.equal(videoCalls[0][3], 'ultra_one'); assert.equal(videoCalls[0][4], undefined); assert.deepEqual(videoCalls[0][11], []); assert.equal(videoCalls[0][14], 4);
    const failed = (await request('/api/studio/jobs?status=failed&q=FLOW_RPC_E_7')).data; assert.equal(failed.total, 1); assert.equal(failed.jobs[0].account, 'pro_one');
    const detail = (await request(`/api/studio/jobs/${failed.jobs[0].id}`)).data; assert.equal(detail.job.status, 'failed'); assert.ok(detail.job.diagnosis);
    require(path.join(root, 'adminDebug')).record('Cookie: SID=secret', 'error');
    const logs = (await request('/api/studio/events')).data; assert.ok(!JSON.stringify(logs).includes('SID=secret')); assert.ok(logs.events.length);
    slow = true; await request('/api/generation-jobs', { endpoint: '/generate-image-pro', acc: 'pro_one', data: { prompt: 'slow' } });
    assert.equal((await request('/api/stop', {})).data.success, true); assert.equal((await request('/api/reset-stop', {})).data.success, true);
    assert.deepEqual((await request('/api/studio/models')).data.images, ['banana-2-lite', 'banana-pro', 'banana-2.1']);
    const badBrowsers = await request('/api/captcha-browsers', { count: 11 }); assert.equal(badBrowsers.status, 400);
    assert.equal((await request('/api/studio/concurrency', { image: 51, video: 10 })).status, 400);
    assert.equal((await request('/api/studio/concurrency', { image: 20, video: 21 })).status, 400);
    assert.equal((await request('/api/generation-limits', { image: 51, video: 10 })).status, 400);
    assert.equal((await request('/api/app-concurrency', { threads: 51 })).status, 400);
    const limits = await request('/api/studio/concurrency', { image: 20, video: 10 }); assert.equal(limits.data.perAccount.image, 20); assert.equal(limits.data.perAccount.video, 10);
    // The overall limit is per-account threads times the number of Pro / Ultra accounts.
    assert.equal(limits.data.limits.image, 20 * Object.values(require(path.join(root, 'utils')).getAccounts()).filter(p => ['pro', 'ultra'].includes(p.type)).length);
    const imported = await request('/api/studio/import-prompts', { file: { name: 'prompts.csv', base64: Buffer.from('STT,Nội dung prompt của segment\n1,"Multi\nline"\n2,Next').toString('base64') } });
    assert.deepEqual(imported.data.sheets[0].prompts, ['Multi\nline', 'Next']);
    await new Promise(resolve => setTimeout(resolve, 180));
});
