const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const { Module } = require('module');
const XLSX = require('xlsx');

const PREFIX = 'vidora-outfit-ui-';
const pixel = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aifoAAAAASUVORK5CYII=', 'base64');
function sheet(file, name, rows) { const book = XLSX.utils.book_new(); XLSX.utils.book_append_sheet(book, XLSX.utils.aoa_to_sheet(rows), name); require('./fileRetry').retry(() => fs.writeFileSync(file, XLSX.write(book, { type: 'buffer', bookType: 'xlsx' }))); }

// Pick CHAR-E-1 + CHAR-E-2 -> E-1 is made and waits for Duyệt, E-2 waits; approving E-1 sends
// E-2 straight away with the approved E-1 image as its reference (same face).
test('outfit waits for the base image to be approved, then runs on its own', async t => {
    const root = fs.mkdtempSync(path.join(os.tmpdir(), PREFIX));
    process.env.NODE_PATH = path.join(__dirname, 'node_modules'); Module._initPaths(); delete process.env.FLOW_API_MODE;
    const app = path.join(root, 'app'); fs.mkdirSync(app);
    for (const name of fs.readdirSync(__dirname)) if (/\.js$/.test(name) && !name.endsWith('.test.js')) fs.copyFileSync(path.join(__dirname, name), path.join(app, name));
    fs.cpSync(path.join(__dirname, 'public'), path.join(app, 'public'), { recursive: true });
    const project = path.join(root, 'Phim O'); fs.mkdirSync(project);
    sheet(path.join(project, 'all-video-prompts.xlsx'), 'video-prompts', [
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)', 'Tóm tắt segment (tiếng Việt)'],
        [1, 'Scene one', 'CHAR-E-1; CHAR-E-2', 8, 'Cảnh 1']
    ]);
    sheet(path.join(project, 'reference-prompts.xlsx'), 'reference-prompts', [['STT', 'Reference ID', 'Prompt tạo reference', 'Chú thích ID nhân vật'], [1, 'CHAR-E-1', 'Eleanor portrait', ''], [2, 'CHAR-E-2', 'Eleanor red dress', '']]);
    for (const d of ['Ảnh tham chiếu', 'Ảnh chờ duyệt', 'Videos']) fs.mkdirSync(path.join(project, d));

    const utils = require(path.join(app, 'utils'));
    utils.saveAccounts({ ultra_a: { name: 'ultra_a', type: 'ultra', credits: 100, status: 'ready', cookie: 'SID=fixture' } }, true);
    utils.saveSettings({ save_path: path.join(root, 'global'), download_mode: 'manual' });
    const logic = require(path.join(app, 'logic')), calls = [];
    logic.uploadImageBananaProLogic = async b64 => `media-${b64.length}`;
    logic.generateProImageLogic = async (prompt, ar, acc, count, refIds) => { calls.push({ prompt, refIds }); return { success: true, media: [{ type: 'image-pro', url: `data:image/png;base64,${pixel.toString('base64')}` }] }; };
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
    await page.click('[data-ptab=refs]');
    await page.waitForSelector('.ref-card[data-ref="CHAR-E-2"]');

    await page.check('.ref-card[data-ref="CHAR-E-1"] [data-ref-select]');
    await page.check('.ref-card[data-ref="CHAR-E-2"] [data-ref-select]');
    await page.click('#ref-generate-selected');
    // E-1 made -> waiting for Duyệt; E-2 shows it waits and has NOT been sent.
    await page.waitForSelector('.ref-card[data-ref="CHAR-E-1"] [data-ref-approve]', { timeout: 20000 });
    await page.waitForSelector('.ref-card[data-ref="CHAR-E-2"] [data-ref-unwait]');
    await new Promise(r => setTimeout(r, 3000));
    assert.deepEqual(calls.map(c => c.prompt), ['Eleanor portrait'], 'outfit not made before the base is approved');
    assert.deepEqual(calls[0].refIds, []);
    // Each card says what it is doing: E-1 waits for Duyệt (and E-2 waits on it), E-2 waits for its main image.
    assert.match(await page.textContent('.ref-card[data-ref="CHAR-E-1"] .ref-live-line'), /chờ bạn duyệt.*1 trang phục chờ ảnh này \(CHAR-E-2\)/);
    assert.match(await page.textContent('.ref-card[data-ref="CHAR-E-2"] .ref-live-line'), /Chờ bạn duyệt ảnh chính CHAR-E-1 · duyệt xong tự tạo/);
    assert.match(await page.textContent('#ref-live'), /1 Chờ ảnh chính/);
    await page.click('#ref-live [data-live-filter="live:waitBase"]');
    assert.deepEqual(await page.$$eval('#project-refs .ref-card', cards => cards.map(c => c.dataset.ref)), ['CHAR-E-2']);
    await page.click('#ref-live [data-live-filter="live:waitBase"]');

    await page.click('.ref-card[data-ref="CHAR-E-1"] [data-ref-approve]');
    await page.waitForFunction(() => document.querySelector('.ref-card[data-ref="CHAR-E-2"] [data-ref-approve]'), null, { timeout: 20000 });
    assert.equal(calls.length, 2);
    assert.match(calls[1].prompt, /^Eleanor red dress\n\nIMPORTANT: .*same person/);
    assert.equal(calls[1].refIds.length, 1, 'the approved CHAR-E-1 image is sent as the face reference');
    assert.equal(await page.locator('.ref-card[data-ref="CHAR-E-2"] [data-ref-unwait]').count(), 0);
    assert.deepEqual(errors, []);
});
