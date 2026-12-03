const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const { Module } = require('module');
const pixel = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aifoAAAAASUVORK5CYII=', 'base64');
const PREFIX = 'vidora-multi-';

test('content errors explain Google codes and never bench an account', () => {
    const explain = require('./contentErrors').explain, pool = require('./accountPool');
    const policy = Object.assign(new Error('Google Flow báo video có thể vi phạm chính sách. [PUBLIC_ERROR_UNSAFE_GENERATION; PROMINENT_PEOPLE]'), { code: 'FLOW_VIDEO_POLICY_REJECTED', googleResponse: { publicCode: 'PUBLIC_ERROR_UNSAFE_GENERATION', reason: 'PROMINENT_PEOPLE' } });
    const p = explain(policy);
    assert.equal(p.category, 'content'); assert.equal(p.reason, 'PROMINENT_PEOPLE'); assert.match(p.hint, /người nổi tiếng \/ nghệ sĩ/); assert.match(p.hint, /Sửa prompt/);
    assert.equal(pool.issue(policy), null, 'a policy rejection is not an account problem');
    const image = explain(Object.assign(new Error('x [PUBLIC_ERROR_IP_INPUT_IMAGE; IP_PROHIBITED]'), { code: 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED' }));
    assert.equal(image.category, 'content'); assert.equal(image.publicCode, 'PUBLIC_ERROR_IP_INPUT_IMAGE'); assert.match(image.hint, /Đổi ảnh tham chiếu/);
    const auth = Object.assign(new Error('Token hết hạn hoặc không hợp lệ (401)'), { code: 401 });
    assert.equal(pool.issue(auth), 'authentication'); assert.equal(explain(auth).category, 'account');
    assert.equal(pool.issue(Object.assign(new Error('Google Flow Error: PUBLIC_ERROR_DAILY_QUOTA_REACHED'), { code: 'PUBLIC_ERROR_DAILY_QUOTA_REACHED' })), 'daily-quota');
    assert.equal(explain(Object.assign(new Error('Google Flow Error: PUBLIC_ERROR_SOMETHING_NEW'), { code: 'PUBLIC_ERROR_SOMETHING_NEW' })).title, 'Google trả mã PUBLIC_ERROR_SOMETHING_NEW');
});

test('a run spreads scenes over several accounts at once, benches a failing account and reports content errors per scene', async t => {
    const root = fs.mkdtempSync(path.join(os.tmpdir(), PREFIX));
    process.env.NODE_PATH = path.join(__dirname, 'node_modules'); Module._initPaths(); delete process.env.FLOW_API_MODE;
    for (const name of fs.readdirSync(__dirname)) if (/\.js$/.test(name) && !name.endsWith('.test.js')) fs.copyFileSync(path.join(__dirname, name), path.join(root, name));
    fs.cpSync(path.join(__dirname, 'public'), path.join(root, 'public'), { recursive: true });
    const refs = path.join(root, 'refs'); fs.mkdirSync(refs);
    const files = ['CHAR-A-1', 'LOC-1'].map(id => { const file = path.join(refs, `${id}.png`); fs.writeFileSync(file, Buffer.concat([pixel, Buffer.from(id)])); return file; });
    const utils = require(path.join(root, 'utils'));
    utils.saveAccounts(Object.fromEntries(['ultra_a', 'ultra_b', 'ultra_c'].map(name => [name, { name, type: 'ultra', credits: 100, status: 'ready', cookie: 'SID=fixture' }])), true);
    const logic = require(path.join(root, 'logic'));
    const uploads = [], calls = [], active = new Map(); let peakAccounts = 0;
    logic.uploadImageBananaProLogic = async (b64, acc) => { uploads.push(acc); return `${acc}:${b64.length}`; };
    logic.generateVideoLogic = async (...args) => {
        const [prompt, , , acc, image, , , , , , , refs] = args;
        calls.push({ prompt, acc, ids: [image, ...refs] });
        active.set(acc, (active.get(acc) || 0) + 1); peakAccounts = Math.max(peakAccounts, [...active.values()].filter(Boolean).length);
        try {
            await new Promise(resolve => setTimeout(resolve, 120));
            if (acc === 'ultra_b') throw Object.assign(new Error('Token hết hạn hoặc không hợp lệ (401) cho account [ultra_b]'), { code: 401, permanent: true });
            if (prompt.includes('famous singer')) throw Object.assign(new Error('Google Flow báo video có thể vi phạm chính sách. Hãy đổi prompt hoặc ảnh/video nguồn rồi thử lại. [PUBLIC_ERROR_UNSAFE_GENERATION; PROMINENT_PEOPLE]'), { code: 'FLOW_VIDEO_POLICY_REJECTED', permanent: true, googleResponse: { stage: 'video-status', publicCode: 'PUBLIC_ERROR_UNSAFE_GENERATION', reason: 'PROMINENT_PEOPLE' } });
            return { success: true, media: [{ type: 'video', url: 'https://flow-content.google/video/fixture' }] };
        } finally { active.set(acc, active.get(acc) - 1); }
    };
    const { app } = require(path.join(root, 'server'));
    const server = app.listen(0, '127.0.0.1'); await new Promise(resolve => server.once('listening', resolve));
    t.after(async () => { server.closeAllConnections(); await new Promise(resolve => server.close(resolve)); const target = path.resolve(root); assert.ok(target.startsWith(path.resolve(os.tmpdir()) + path.sep) && path.basename(target).startsWith(PREFIX)); fs.rmSync(target, { recursive: true, force: true }); });
    const base = `http://127.0.0.1:${server.address().port}`;
    const request = async (route, body) => { const r = await fetch(base + route, { method: body ? 'POST' : 'GET', headers: { 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined }); return { status: r.status, data: await r.json() }; };

    const limits = await request('/api/studio/concurrency', { image: 20, video: 2 });
    assert.equal(limits.data.perAccount.video, 2); assert.equal(limits.data.limits.video, 6, '2 video threads per account x 3 accounts');
    const accounts = ['ultra_a', 'ultra_b', 'ultra_c'];
    const scenes = Array.from({ length: 9 }, (_, i) => i === 4 ? 'Scene 5 with a famous singer' : `Scene ${i + 1}`);
    const jobs = [];
    for (const prompt of scenes) {
        // Like the UI: a 429 means every account's threads are busy, so wait and resend.
        let r;
        for (;;) {
            r = await request('/api/generation-jobs', { endpoint: '/generate-video', accounts, data: { prompt, aspectRatio: '16:9', resolution: '720p', videoModel: 'omi-1.2', videoDuration: 15, mode: 'image-to-video', referencePaths: files, segment: jobs.length + 1 } });
            if (r.status !== 429) break;
            await new Promise(resolve => setTimeout(resolve, 40));
        }
        assert.equal(r.status, 202, JSON.stringify(r.data)); jobs.push(r.data.jobId);
    }
    const results = [];
    for (const id of jobs) {
        let r; for (let i = 0; i < 200; i++) { r = await request(`/api/generation-jobs/${id}`); if (r.data.status === 'done') break; await new Promise(resolve => setTimeout(resolve, 50)); }
        assert.equal(r.data.status, 'done'); results.push(r.data.result);
    }
    const ok = results.filter(r => r.success !== false), failed = results.filter(r => r.success === false);
    assert.equal(ok.length, 8, JSON.stringify(failed));
    assert.ok(ok.every(r => ['ultra_a', 'ultra_c'].includes(r.account)), 'no finished scene uses the benched account');
    assert.ok(new Set(ok.map(r => r.account)).size === 2, 'both healthy accounts produce scenes');
    assert.ok(peakAccounts >= 2, 'several accounts generate at the same time');
    assert.ok(results.some(r => r.failovers?.some(f => f.account === 'ultra_b' && f.reason === 'authentication')), 'a scene that hit ultra_b moved to another account');
    assert.ok(calls.filter(c => c.acc === 'ultra_b').length <= 2, 'ultra_b stops receiving scenes once benched');
    // The policy failure stays on its scene, with Google's code and reason.
    assert.equal(failed.length, 1);
    assert.equal(failed[0].explanation.category, 'content'); assert.equal(failed[0].explanation.reason, 'PROMINENT_PEOPLE');
    assert.equal(failed[0].errorCode, 'FLOW_VIDEO_POLICY_REJECTED'); assert.ok(['ultra_a', 'ultra_c'].includes(failed[0].account));
    // Reference files are uploaded for the account that runs the scene; IDs never cross accounts.
    assert.ok(calls.every(c => c.ids.length === 2 && c.ids.every(id => id.startsWith(c.acc + ':'))));
    const pool = await request('/api/studio/account-pool');
    assert.deepEqual(pool.data.benched.map(b => b.account), ['ultra_b']);
    assert.deepEqual((await request('/api/studio/account-pool/release', { account: 'ultra_b' })).data.benched, []);
    // A run with a single account always uses it, even right after it was benched elsewhere.
    await request('/api/studio/account-pool/release', {});
    const single = await request('/api/generation-jobs', { endpoint: '/generate-video', acc: 'ultra_a', data: { prompt: 'Solo', aspectRatio: '16:9', resolution: '720p', videoModel: 'omi-1.2', videoDuration: 15, mode: 'image-to-video', referencePaths: files } });
    assert.equal(single.status, 202);
    // Invalid accounts in the list are refused before anything is queued.
    const bad = await request('/api/generation-jobs', { endpoint: '/generate-video', accounts: ['ultra_a', 'nope'], data: { prompt: 'x', videoModel: 'omi-1.2', videoDuration: 15, mode: 'image-to-video', referencePaths: files } });
    assert.equal(bad.status, 400); assert.match(bad.data.error, /nope/);
});

test('desktop UI: tick several accounts, see the real account and content hint, edit the prompt and retry, export failed scenes', async t => {
    const root = fs.mkdtempSync(path.join(os.tmpdir(), PREFIX));
    process.env.NODE_PATH = path.join(__dirname, 'node_modules'); Module._initPaths(); delete process.env.FLOW_API_MODE;
    for (const name of fs.readdirSync(__dirname)) if (/\.js$/.test(name) && !name.endsWith('.test.js')) fs.copyFileSync(path.join(__dirname, name), path.join(root, name));
    fs.cpSync(path.join(__dirname, 'public'), path.join(root, 'public'), { recursive: true });
    const utils = require(path.join(root, 'utils'));
    utils.getCreditStatusLogic = async () => ({ credits: 100 });
    utils.saveAccounts({ ultra_a: { name: 'ultra_a', type: 'ultra', credits: 100, status: 'ready', cookie: 'SID=fixture' }, ultra_b: { name: 'ultra_b', type: 'ultra', credits: 100, status: 'ready', cookie: 'SID=fixture' } }, true);
    const logic = require(path.join(root, 'logic')), calls = [];
    logic.generateVideoLogic = async (...args) => {
        const [prompt, , , acc] = args; calls.push({ prompt, acc });
        await new Promise(resolve => setTimeout(resolve, 60));
        if (prompt.includes('famous singer')) throw Object.assign(new Error('Google Flow báo video có thể vi phạm chính sách. [PUBLIC_ERROR_UNSAFE_GENERATION; PROMINENT_PEOPLE]'), { code: 'FLOW_VIDEO_POLICY_REJECTED', permanent: true, googleResponse: { publicCode: 'PUBLIC_ERROR_UNSAFE_GENERATION', reason: 'PROMINENT_PEOPLE' } });
        return { success: true, media: [{ type: 'video', url: 'https://flow-content.google/video/fixture' }] };
    };
    const { app } = require(path.join(root, 'server'));
    const server = app.listen(0, '127.0.0.1'); await new Promise(resolve => server.once('listening', resolve));
    let browser;
    t.after(async () => { if (browser) await browser.close(); server.closeAllConnections(); await new Promise(resolve => server.close(resolve)); const target = path.resolve(root); assert.ok(target.startsWith(path.resolve(os.tmpdir()) + path.sep) && path.basename(target).startsWith(PREFIX)); fs.rmSync(target, { recursive: true, force: true }); });
    const { chromium } = require('playwright-core');
    browser = await chromium.launch({ executablePath: 'C:/Program Files/Google/Chrome/Application/chrome.exe', headless: true });
    const page = await browser.newPage({ viewport: { width: 1440, height: 1000 }, acceptDownloads: true });
    const pageErrors = []; page.on('pageerror', error => pageErrors.push(error.message));
    await page.goto(`http://127.0.0.1:${server.address().port}`); await page.waitForFunction(() => document.querySelectorAll('#active-account option').length === 3);
    await page.click('[data-mode="text-video"]'); await page.selectOption('#video-model', 'omi-1.2');
    await page.click('#run-accounts-box summary'); await page.click('#run-accounts-all');
    assert.match(await page.locator('#account-note').textContent(), /Chạy 2 tài khoản cùng lúc/);
    await page.fill('#prompts', 'Scene one\nScene two with a famous singer\nScene three\nScene four');
    await page.click('#generate');
    await page.waitForFunction(() => document.querySelector('#stat-success').textContent === '3' && document.querySelector('#stat-failed').textContent === '1');
    assert.deepEqual([...new Set(calls.map(c => c.acc))].sort(), ['ultra_a', 'ultra_b'], 'both ticked accounts generate');
    const accountsShown = await page.locator('#tasks .task-account').allTextContents();
    assert.ok(accountsShown.every(a => ['ultra_a', 'ultra_b'].includes(a)), `the card shows the account that ran the scene: ${accountsShown}`);
    await page.click('[data-view="errors"]');
    const hint = await page.locator('#errors .task-hint').first().textContent();
    assert.match(hint, /Lỗi nội dung/); assert.match(hint, /PROMINENT_PEOPLE/); assert.match(hint, /người nổi tiếng/);
    const downloadEvent = page.waitForEvent('download'); await page.click('#export-errors'); const download = await downloadEvent;
    assert.match(download.suggestedFilename(), /^canh-loi-.*\.xlsx$/);
    const XLSX = require('xlsx'), sheet = XLSX.read(fs.readFileSync(await download.path())).Sheets['Cảnh lỗi'];
    const rows = XLSX.utils.sheet_to_json(sheet, { header: 1 });
    assert.equal(rows.length, 2); assert.equal(rows[1][6], 'PROMINENT_PEOPLE'); assert.equal(rows[1][9], 'Scene two with a famous singer');
    await page.click('#errors [data-task-action="edit"]');
    assert.equal(await page.locator('#edit-prompt').inputValue(), 'Scene two with a famous singer');
    await page.fill('#edit-prompt', 'Scene two with an unnamed street musician'); await page.click('#edit-submit');
    await page.waitForFunction(() => document.querySelector('#stat-success').textContent === '4');
    assert.equal(calls.at(-1).prompt, 'Scene two with an unnamed street musician');
    assert.deepEqual(pageErrors, []);
});
