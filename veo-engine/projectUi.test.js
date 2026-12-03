const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const { Module } = require('module');
const XLSX = require('xlsx');

const PREFIX = 'vidora-project-ui-';
const pixel = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aifoAAAAASUVORK5CYII=', 'base64');
function sheet(file, name, rows) { const book = XLSX.utils.book_new(); XLSX.utils.book_append_sheet(book, XLSX.utils.aoa_to_sheet(rows), name); require('./fileRetry').retry(() => fs.writeFileSync(file, XLSX.write(book, { type: 'buffer', bookType: 'xlsx' }))); }

test('project screen: open by path, see what is missing, make and approve references, flag an image, run only ready scenes and resume', async t => {
    const root = fs.mkdtempSync(path.join(os.tmpdir(), PREFIX));
    process.env.NODE_PATH = path.join(__dirname, 'node_modules'); Module._initPaths(); delete process.env.FLOW_API_MODE;
    const app = path.join(root, 'app'); fs.mkdirSync(app);
    for (const name of fs.readdirSync(__dirname)) if (/\.js$/.test(name) && !name.endsWith('.test.js')) fs.copyFileSync(path.join(__dirname, name), path.join(app, name));
    fs.cpSync(path.join(__dirname, 'public'), path.join(app, 'public'), { recursive: true });
    // Project: 001 done, 002 needs LOC-2 (missing), 003 + 004 ready. CHAR-B-1 is waiting for approval.
    const project = path.join(root, 'Phim A'); fs.mkdirSync(project);
    sheet(path.join(project, 'all-video-prompts.xlsx'), 'video-prompts', [
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)', 'Tóm tắt segment (tiếng Việt)'],
        [1, 'Scene one', 'CHAR-A-1; LOC-1', 8, 'Mở đầu'], [2, 'Scene two', 'CHAR-A-1; LOC-2', 9, 'Hội trường'],
        [3, 'Scene three', 'CHAR-A-1', 13, 'Cận mặt'], [4, 'Scene four', 'LOC-1', 6, 'Toàn cảnh']
    ]);
    sheet(path.join(project, 'reference-prompts.xlsx'), 'reference-prompts', [['STT', 'Reference ID', 'Prompt tạo reference', 'Chú thích ID nhân vật'], [1, 'CHAR-A-1', 'Portrait A', 'Anna · váy xanh'], [2, 'CHAR-B-1', 'Portrait B', 'Ben'], [3, 'LOC-1', 'Room', ''], [4, 'LOC-2', 'Hall', 'Hội trường']]);
    for (const d of ['Ảnh tham chiếu', 'Ảnh chờ duyệt', 'Videos']) fs.mkdirSync(path.join(project, d));
    for (const id of ['CHAR-A-1', 'LOC-1']) fs.writeFileSync(path.join(project, 'Ảnh tham chiếu', `${id}.png`), pixel);
    fs.writeFileSync(path.join(project, 'Ảnh chờ duyệt', 'CHAR-B-1.png'), pixel);
    fs.writeFileSync(path.join(project, 'Videos', '001.mp4'), 'done');

    const utils = require(path.join(app, 'utils'));
    utils.saveAccounts({ ultra_a: { name: 'ultra_a', type: 'ultra', credits: 100, status: 'ready', cookie: 'SID=fixture' } }, true);
    utils.saveSettings({ save_path: path.join(root, 'global'), download_mode: 'manual' });
    const logic = require(path.join(app, 'logic')), calls = [];
    logic.uploadImageBananaProLogic = async b64 => `media-${b64.length}`;
    logic.generateProImageLogic = async prompt => { calls.push({ kind: 'image', prompt }); return { success: true, media: [{ type: 'image-pro', url: `data:image/png;base64,${pixel.toString('base64')}` }] }; };
    // Scene two "renders" until the test releases it, reporting progress like the real poller.
    let release; const gate = new Promise(r => { release = r; });
    const progress = require(path.join(app, 'jobProgress'));
    logic.generateVideoLogic = async (...a) => {
        calls.push({ kind: 'video', prompt: a[0], duration: a[14], model: a[13] });
        if (a[0] === 'Scene two') { progress.report('video-submit'); progress.report('video-submit-accepted'); for (let i = 1; !(await Promise.race([gate.then(() => true), new Promise(r => setTimeout(() => r(false), 200))])); i++) progress.report('render-poll', { polls: i, seconds: i }); }
        return { success: true, media: [{ type: 'video', url: `data:video/mp4;base64,${Buffer.from(a[0]).toString('base64')}` }] }; };
    const { app: server } = require(path.join(app, 'server'));
    const listener = server.listen(0, '127.0.0.1'); await new Promise(r => listener.once('listening', r));
    const { chromium } = require('playwright-core');
    const browser = await chromium.launch({ executablePath: 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe', headless: true });
    t.after(async () => { await browser.close(); listener.closeAllConnections(); await new Promise(r => listener.close(r)); require(path.join(app, 'projectScenes')).unwatchAll(); fs.rmSync(root, { recursive: true, force: true }); });
    const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
    const errors = []; page.on('pageerror', e => errors.push(e.message));
    page.on('dialog', d => d.accept());
    await page.goto(`http://127.0.0.1:${listener.address().port}`);
    await page.waitForFunction(() => document.querySelectorAll('#active-account option').length === 2);
    await page.selectOption('#active-account', 'ultra_a');

    await page.click('[data-view=project]');
    await page.fill('#project-empty-input', project); await page.press('#project-empty-input', 'Enter');
    await page.waitForSelector('.clip-row');
    const text = sel => page.$eval(sel, el => el.textContent);
    assert.equal(await text('#project-name'), 'Phim A');
    assert.match(await text('#project-paths-toggle'), /Đường dẫn · 5\/10/);
    const counts = async () => page.$$eval('.count-chip', els => Object.fromEntries(els.map(e => [e.className.split(' ')[1], Number(e.querySelector('b').textContent)])));
    assert.deepEqual(await counts(), { done: 1, ready: 2, missing: 1, error: 0, running: 0, 'ref-missing': 1, 'ref-pending': 1, 'ref-flagged': 0 });
    assert.deepEqual(await page.$$eval('.clip-row[data-scene="002"] .ref-chip.missing', els => els.map(e => e.textContent.trim())), ['⚠ LOC-2']);
    assert.equal(await text('#project-run'), '▶ Chạy 2 cảnh');
    // Only the list scrolls: the project header is outside the scrolling element.
    assert.equal(await page.$eval('#project-scroll', el => getComputedStyle(el).overflowY), 'auto');
    assert.equal(await page.$eval('main', el => getComputedStyle(el).overflowY), 'hidden');

    // Reference tab: missing card, pending card; generate only the missing one.
    await page.click('[data-ptab=refs]');
    await page.waitForSelector('.ref-card[data-ref="LOC-2"].missing');
    assert.equal(await text('#tab-refs-count'), '2/4');
    // Overview strip: grouped counts, missing first, click jumps to the card.
    assert.match(await text('#ref-overview .ov-summary'), /2\/4 đã có · 1 thiếu · 1 chờ duyệt/);
    assert.deepEqual(await page.$$eval('#ref-overview .ov-row', rows => rows.map(r => [r.querySelector('.ov-group').textContent, [...r.querySelectorAll('.ov-chip')].map(c => c.className.split(' ')[1] + ':' + c.dataset.ovId)])),
        [['Nhân vật1/2', ['pending:CHAR-B-1', 'ready:CHAR-A-1']], ['Bối cảnh1/2', ['missing:LOC-2', 'ready:LOC-1']]]);
    await page.check('#ov-missing-only');
    assert.equal(await page.$$eval('#ref-overview .ov-chip.ready', els => els.length), 0);
    await page.uncheck('#ov-missing-only');
    await page.click('[data-ptab=clips]');
    await page.click('#ref-overview [data-ov-id="LOC-2"]');
    await page.waitForSelector('.ref-card[data-ref="LOC-2"].pulse');
    assert.equal(await page.isVisible('#project-refs'), true);
    // An empty filter offers a way back.
    await page.selectOption('#ref-filter', 'flagged');
    await page.click('[data-filter-reset=ref]');
    assert.equal(await page.inputValue('#ref-filter'), 'all');
    assert.match(await text('.ref-card[data-ref="CHAR-B-1"] .status-pill'), /Chờ duyệt/);
    assert.match(await text('#ref-generate-missing'), /\(1\)/);
    await page.click('#ref-generate-missing');
    await page.waitForFunction(() => document.querySelector('.ref-card[data-ref="LOC-2"]')?.classList.contains('pending'), null, { timeout: 15000 });
    assert.deepEqual(calls.filter(c => c.kind === 'image').map(c => c.prompt), ['Hall']);
    assert.ok(fs.existsSync(path.join(project, 'Ảnh chờ duyệt', 'LOC-2.png')));
    await page.click('.ref-card[data-ref="LOC-2"] [data-ref-approve]');
    await page.waitForFunction(() => document.querySelector('.ref-card[data-ref="LOC-2"]')?.classList.contains('ready'));
    assert.ok(fs.existsSync(path.join(project, 'Ảnh tham chiếu', 'LOC-2.png')));

    // Flag CHAR-A-1: it stays in place and keeps being used; the card shows the warning.
    await page.click('.ref-card[data-ref="CHAR-A-1"] [data-ref-flag]');
    await page.selectOption('#project-flag-type', 'celebrity');
    await page.click('#project-flag-form button[type=submit]');
    await page.waitForSelector('.ref-card[data-ref="CHAR-A-1"].flagged .ref-flag.celebrity');
    assert.match(await text('.ref-card[data-ref="CHAR-A-1"] .ref-flag'), /Nghi người nổi tiếng/);
    assert.ok(fs.existsSync(path.join(project, 'Ảnh tham chiếu', 'CHAR-A-1.png')));
    // Edit its prompt (sheet stays untouched).
    await page.click('.ref-card[data-ref="CHAR-A-1"] [data-ref-prompt]');
    await page.fill('#project-prompt-text', 'Portrait A, ordinary face');
    await page.click('#project-prompt-save');
    await page.waitForSelector('.ref-card[data-ref="CHAR-A-1"] .badge');
    await page.screenshot({ path: path.join(root, 'refs.png') });

    // Run: 002 is now ready too (LOC-2 approved) -> three scenes, saved into Videos/.
    await page.click('[data-ptab=clips]');
    await page.waitForFunction(() => document.getElementById('project-run').textContent === '▶ Chạy 3 cảnh');
    await page.click('#project-run');
    // While it runs the screen shows the real step, a timer and the run bar.
    await page.waitForFunction(() => /Google đang tạo video/.test(document.querySelector('.clip-row[data-scene="002"] .run-prog')?.textContent || ''), null, { timeout: 60000 });
    assert.match(await text('.clip-row[data-scene="002"] .status-pill'), /Đang chạy/);
    assert.match(await text('.clip-row[data-scene="002"] .run-prog'), /ultra_a/);
    assert.match(await text('.clip-row[data-scene="002"] .run-prog'), /cập nhật \d+s trước/);
    assert.match(await text('#project-runbar'), /Đang chạy [0-9]+ cảnh/);
    assert.match(await text('#project-runbar'), /Lần chạy này: \d+ xong/);
    await page.screenshot({ path: path.join(root, 'running.png') });
    release();
    await page.waitForFunction(() => document.querySelectorAll('.clip-row.done').length === 4, null, { timeout: 20000 });
    await page.waitForFunction(() => /Lần chạy đã kết thúc/.test(document.getElementById('project-runbar').textContent) && /3 xong/.test(document.getElementById('project-runbar').textContent), null, { timeout: 10000 });
    assert.equal(await page.$$eval('.run-prog', els => els.length), 0);
    assert.deepEqual(fs.readdirSync(path.join(project, 'Videos')).sort(), ['001.mp4', '002.mp4', '003.mp4', '004.mp4']);
    const videos = calls.filter(c => c.kind === 'video');
    assert.deepEqual(videos.map(c => c.prompt).sort(), ['Scene four', 'Scene three', 'Scene two']);
    assert.deepEqual(videos.map(c => [c.prompt, c.duration]).sort(), [['Scene four', 6], ['Scene three', 15], ['Scene two', 10]]);
    assert.ok(!fs.existsSync(path.join(root, 'global')));
    assert.match(await text('#project-nav-count'), /4\/4/);
    // Reload the app (= reopen): nothing left to run.
    await page.reload();
    await page.waitForFunction(() => document.querySelectorAll('#active-account option').length === 2);
    await page.click('[data-view=project]');
    await page.waitForFunction(() => document.querySelectorAll('.clip-row.done').length === 4);
    assert.equal(await text('#project-run'), '▶ Chạy 0 cảnh');
    // Explicit re-run of one done scene adds a numbered file.
    await page.click('.clip-row[data-scene="003"] [data-scene-rerun]');
    await page.waitForFunction(() => /2 bản/.test(document.querySelector('.clip-row[data-scene="003"] .clip-status')?.textContent || ''), null, { timeout: 20000 });
    assert.ok(fs.existsSync(path.join(project, 'Videos', '003_(1).mp4')));
    await page.screenshot({ path: path.join(root, 'clips.png') });
    const artifacts = path.join(__dirname, 'artifacts');
    try { fs.mkdirSync(artifacts, { recursive: true }); fs.copyFileSync(path.join(root, 'refs.png'), path.join(artifacts, 'project-refs.png')); fs.copyFileSync(path.join(root, 'clips.png'), path.join(artifacts, 'project-clips.png')); fs.copyFileSync(path.join(root, 'running.png'), path.join(artifacts, 'project-running.png')); } catch (_) {}
    assert.deepEqual(errors, []);
});

test('project errors on screen: automatic suspect flags, Claude analysis with a suggestion, probe, fix and re-run', async t => {
    const root = fs.mkdtempSync(path.join(os.tmpdir(), PREFIX));
    process.env.NODE_PATH = path.join(__dirname, 'node_modules'); Module._initPaths(); delete process.env.FLOW_API_MODE;
    const app = path.join(root, 'app'); fs.mkdirSync(app);
    for (const name of fs.readdirSync(__dirname)) if (/\.js$/.test(name) && !name.endsWith('.test.js')) fs.copyFileSync(path.join(__dirname, name), path.join(app, name));
    fs.cpSync(path.join(__dirname, 'public'), path.join(app, 'public'), { recursive: true });
    const project = path.join(root, 'Phim B'); fs.mkdirSync(project);
    sheet(path.join(project, 'all-video-prompts.xlsx'), 'video-prompts', [
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)', 'Tóm tắt segment (tiếng Việt)'],
        [1, 'Scene one', 'CHAR-A-1', 8, 'Một'], [2, 'Scene two with X and Y', 'CHAR-A-1; CHAR-X-1; CHAR-Y-1', 8, 'Hai']
    ]);
    sheet(path.join(project, 'reference-prompts.xlsx'), 'reference-prompts', [['Reference ID', 'Prompt tạo reference'], ['CHAR-A-1', 'A'], ['CHAR-X-1', 'X glamorous star'], ['CHAR-Y-1', 'Y']]);
    for (const d of ['Ảnh tham chiếu', 'Ảnh chờ duyệt', 'Videos']) fs.mkdirSync(path.join(project, d));
    for (const id of ['CHAR-A-1', 'CHAR-X-1', 'CHAR-Y-1']) { const f = path.join(project, 'Ảnh tham chiếu', `${id}.png`); fs.writeFileSync(f, Buffer.concat([pixel, Buffer.from(id)])); const old = new Date(Date.now() - 3600e3); fs.utimesSync(f, old, old); }
    const utils = require(path.join(app, 'utils'));
    utils.saveAccounts({ ultra_a: { name: 'ultra_a', type: 'ultra', credits: 100, status: 'ready', cookie: 'SID=fixture' } }, true);
    const logic = require(path.join(app, 'logic'));
    let blockX = true;
    const xBytes = Buffer.concat([pixel, Buffer.from('CHAR-X-1')]).toString('base64');
    logic.uploadImageBananaProLogic = async b64 => b64 === xBytes ? 'media-X' : `media-${b64.length}`;
    logic.generateProImageLogic = async () => ({ success: true, media: [{ type: 'image-pro', url: `data:image/png;base64,${pixel.toString('base64')}` }] });
    logic.generateVideoLogic = async (...a) => {
        const ids = [a[4], ...(a[11] || [])];
        if (blockX && ids.includes('media-X')) throw Object.assign(new Error('Google Flow báo video vi phạm. [PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED]'), { code: 'FLOW_VIDEO_POLICY_REJECTED', permanent: true });
        return { success: true, media: [{ type: 'video', url: `data:video/mp4;base64,${Buffer.from(a[0]).toString('base64')}` }] };
    };
    const claude = require(path.join(app, 'claudeAnalyzer'));
    claude._setSettingsFile(path.join(root, 'claude-settings.json'));
    let asked = null;
    claude._setTransport({ status: async () => ({ available: true, path: 'claude', version: '9.9 (fake)' }), call: async (mode, ctx) => { asked = ctx.data; return { model: 'fake', result: { cause: 'reference_image', confidence: 'high', summary: 'Ảnh CHAR-X-1 trông giống người nổi tiếng.', suspects: [{ id: 'CHAR-X-1', reason: 'kiểu ảnh tạp chí' }], fix: { type: 'reference_prompt', referencePrompts: [{ id: 'CHAR-X-1', prompt: 'X, ordinary everyday face, freckles', change: 'bỏ kiểu ảnh tạp chí' }], videoPrompts: [], appIssue: '' }, evidence: ['CHAR-Y-1 chưa rõ'] } }; } });
    const { app: server } = require(path.join(app, 'server'));
    const listener = server.listen(0, '127.0.0.1'); await new Promise(r => listener.once('listening', r));
    const { chromium } = require('playwright-core');
    const browser = await chromium.launch({ executablePath: 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe', headless: true });
    t.after(async () => { await browser.close(); listener.closeAllConnections(); await new Promise(r => listener.close(r)); require(path.join(app, 'projectScenes')).unwatchAll(); fs.rmSync(root, { recursive: true, force: true }); });
    const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
    const errors = []; page.on('pageerror', e => errors.push(e.message));
    page.on('dialog', d => d.accept());
    await page.goto(`http://127.0.0.1:${listener.address().port}`);
    await page.waitForFunction(() => document.querySelectorAll('#active-account option').length === 2);
    await page.selectOption('#active-account', 'ultra_a');
    await page.click('[data-view=project]');
    await page.fill('#project-empty-input', project); await page.press('#project-empty-input', 'Enter');
    await page.waitForSelector('.clip-row');
    await page.waitForFunction(() => /trên máy/.test(document.getElementById('claude-status').textContent));
    // The Claude settings (API key) are reachable from the sidebar on any screen.
    await page.click('[data-view=create]');
    await page.click('#nav-claude');
    await page.waitForSelector('#claude-dialog[open] #claude-key');
    await page.fill('#claude-key', 'sk-ant-api03-' + 'k'.repeat(40));
    await page.click('#claude-form button[type=submit]');
    await page.waitForFunction(() => /đã lưu/.test(document.getElementById('claude-state').textContent));
    assert.ok(!(await page.textContent('#claude-state')).includes('k'.repeat(20)), 'key shown masked');
    await page.click('#claude-dialog [data-close=claude-dialog]');
    await page.click('[data-view=project]');
    // Run: scene 2 fails as celebrity; X and Y never passed elsewhere -> both flagged automatically.
    await page.click('#project-run');
    await page.waitForSelector('.clip-row[data-scene="002"].error', { timeout: 20000 });
    assert.match(await page.textContent('.clip-row[data-scene="002"] .clip-error'), /PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED/);
    assert.equal(await page.isHidden('#project-analyze-all'), false);
    await page.click('[data-ptab=refs]');
    await page.waitForSelector('.ref-card[data-ref="CHAR-X-1"].flagged');
    await page.waitForSelector('.ref-card[data-ref="CHAR-Y-1"].flagged');
    // Scenes run in parallel: A may be flagged for a moment if scene 2 fails before scene 1 is
    // saved; scene 1's success clears that automatic flag.
    await page.waitForFunction(() => !document.querySelector('.ref-card[data-ref="CHAR-A-1"]').classList.contains('flagged'), null, { timeout: 15000 });
    assert.ok(fs.existsSync(path.join(project, 'Ảnh tham chiếu', 'CHAR-X-1.png')), 'flagged image stays');
    // Probe Y alone: passes -> its automatic flag is cleared.
    await page.click('.ref-card[data-ref="CHAR-Y-1"] [data-ref-probe]');
    await page.waitForFunction(() => !document.querySelector('.ref-card[data-ref="CHAR-Y-1"]').classList.contains('flagged'), null, { timeout: 20000 });
    assert.equal(fs.readdirSync(path.join(project, 'Videos')).length, 1, 'probe videos never go to Videos');
    // Claude analysis of X -> dialog with the suggested prompt -> use it -> save & regenerate.
    await page.click('.ref-card[data-ref="CHAR-X-1"] [data-ref-analyze]');
    // The result lands in the "Phân tích lỗi" tab, one to-do per suggestion.
    await page.waitForSelector('#project-analysis .book-card [data-book-act="use"]', { timeout: 20000 });
    assert.deepEqual(asked.failedScenes.map(s => s.key), ['002']);
    assert.match(await page.textContent('#project-analysis'), /Do ảnh tham chiếu/);
    assert.match(await page.textContent('#project-analysis .book-item'), /Chưa làm/);
    assert.match(await page.textContent('#tab-analysis-count'), /1 việc/);
    await page.click('#project-analysis [data-book-act="use"]');
    assert.equal(await page.inputValue('#project-prompt-text'), 'X, ordinary everyday face, freckles');
    await page.click('#project-prompt-save-run');
    // Back on the same analysis; the item follows the work: new image waiting for approval.
    await page.waitForFunction(() => /Ảnh mới chờ duyệt/.test(document.querySelector('#project-analysis .book-item')?.textContent || ''), null, { timeout: 20000 });
    assert.equal(await page.isVisible('#project-analysis'), true);
    // The remade image waits in "Ảnh chờ duyệt" as a replacement; the flagged one stays in use.
    await page.click('#project-analysis [data-goto-ref="CHAR-X-1"]');
    await page.waitForSelector('.ref-card[data-ref="CHAR-X-1"].replacing [data-ref-approve]', { timeout: 20000 });
    await page.waitForSelector('.ref-card[data-ref="CHAR-X-1"] .ref-verdict');
    assert.match(await page.textContent('.ref-card[data-ref="CHAR-X-1"] .ref-current'), /Đang dùng: CHAR-X-1\.png/);
    // Scene 2 is held until the new image is approved or dropped.
    await page.click('[data-ptab=clips]');
    await page.waitForSelector('.clip-row[data-scene="002"].review');
    assert.match(await page.textContent('.clip-row[data-scene="002"] .review-text'), /CHAR-X-1/);
    await page.click('.clip-row[data-scene="002"] [data-goto-ref="CHAR-X-1"]');
    // Approve the new image: the flagged one moves to _loi, scene 2 becomes ready again.
    blockX = false;
    await page.click('.ref-card[data-ref="CHAR-X-1"] [data-ref-approve]');
    await page.waitForFunction(() => document.querySelector('.ref-card[data-ref="CHAR-X-1"]')?.classList.contains('ready'));
    assert.equal(fs.readdirSync(path.join(project, 'Ảnh tham chiếu', '_loi')).length, 1);
    await page.click('[data-ptab=clips]');
    await page.waitForFunction(() => document.querySelector('.clip-row[data-scene="002"]')?.classList.contains('ready'));
    await page.click('#project-run');
    await page.waitForFunction(() => document.querySelectorAll('.clip-row.done').length === 2, null, { timeout: 20000 });
    assert.deepEqual(fs.readdirSync(path.join(project, 'Videos')).sort(), ['001.mp4', '002.mp4']);
    const requests = fs.readdirSync(path.join(project, '.vidora', 'requests'));
    assert.ok(requests.some(n => n.startsWith('002__')) && requests.length >= 3);
    // The analysis item is done once the new image is in use; it stays listed for later.
    await page.click('[data-ptab=analysis]');
    await page.waitForSelector('#project-analysis .book-item.done');
    assert.match(await page.textContent('#tab-analysis-count'), /✓/);
    await page.screenshot({ path: path.join(root, 'errors.png') });
    try { fs.copyFileSync(path.join(root, 'errors.png'), path.join(__dirname, 'artifacts', 'project-errors.png')); } catch (_) {}
    assert.deepEqual(errors, []);
});
