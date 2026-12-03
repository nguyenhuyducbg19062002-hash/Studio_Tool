const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const { Module } = require('module');
const XLSX = require('xlsx');
const importer = require('./promptImport');
const references = require('./referenceFolder');
const pixel = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aifoAAAAASUVORK5CYII=', 'base64');
function workbook(rows) {
    const book = XLSX.utils.book_new();
    XLSX.utils.book_append_sheet(book, XLSX.utils.aoa_to_sheet(rows), 'video-prompts');
    return XLSX.write(book, { type: 'buffer', bookType: 'xlsx' });
}
function tempDir(prefix) { return fs.mkdtempSync(path.join(os.tmpdir(), prefix)); }
function removeTemp(dir, prefix) { const target = path.resolve(dir); assert.ok(target.startsWith(path.resolve(os.tmpdir()) + path.sep) && path.basename(target).startsWith(prefix)); fs.rmSync(target, { recursive: true, force: true }); }
test('Excel import keeps each segment\'s Reference IDs in column order', () => {
    const result = importer.parse(workbook([
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)'],
        ['1', 'Scene one', 'CHAR-HANK-1; CHAR-TESSA-1; LOC-27', '15'],
        ['2', 'Scene two', '@char-tessa-1, LOC-1', '15'],
        ['3', 'Scene three', '', '15']
    ]));
    assert.deepEqual(result.sheets[0].references, [['CHAR-HANK-1', 'CHAR-TESSA-1', 'LOC-27'], ['CHAR-TESSA-1', 'LOC-1'], []]);
    assert.equal(result.sheets[0].referenceColumn.letter, 'C');
    assert.equal(result.sheets[0].durationColumn.letter, 'D'); assert.deepEqual(result.sheets[0].durations, [15, 15, 15]);
    // The reference sheet's singular "Reference ID" is the output name, not an input list.
    assert.equal(importer.parse(workbook([['Reference ID', 'Prompt'], ['CHAR-TESSA-1', 'Portrait']])).sheets[0].references, undefined);
});
test('Reference folder scan maps file names to IDs and reports missing images per segment', t => {
    const dir = tempDir('vidora-refs-');
    t.after(() => removeTemp(dir, 'vidora-refs-'));
    for (const name of ['CHAR-TESSA-1.png', 'char-hank-1.jpg', 'LOC-27.webp', 'LOC-27.png', 'notes.txt']) fs.writeFileSync(path.join(dir, name), pixel);
    fs.mkdirSync(path.join(dir, 'CHAR-SUB-1.png'));
    const scan = references.scan(dir);
    assert.deepEqual(Object.keys(scan.images).sort(), ['CHAR-HANK-1', 'CHAR-TESSA-1', 'LOC-27']);
    assert.equal(scan.images['LOC-27'].name, 'LOC-27.png', 'png wins over other formats for the same ID');
    assert.deepEqual(scan.duplicates, ['LOC-27']);
    assert.deepEqual(references.check(scan, [['CHAR-HANK-1', 'LOC-27'], ['CHAR-TESSA-1', 'CHAR-NORA-1', 'LOC-1']]).map(r => r.missing), [[], ['CHAR-NORA-1', 'LOC-1']]);
    assert.throws(() => references.scan(path.join(dir, 'missing')), /Không mở được/);
    assert.throws(() => references.scan(''), /Chưa chọn/);
});
test('desktop UI: video segments use their own reference images from the chosen folder and skip incomplete ones', async t => {
    const root = tempDir('vidora-ref-ui-');
    process.env.NODE_PATH = path.join(__dirname, 'node_modules'); Module._initPaths(); delete process.env.FLOW_API_MODE;
    for (const name of fs.readdirSync(__dirname)) if (/\.js$/.test(name) && !name.endsWith('.test.js')) fs.copyFileSync(path.join(__dirname, name), path.join(root, name));
    fs.cpSync(path.join(__dirname, 'public'), path.join(root, 'public'), { recursive: true });
    const folder = path.join(root, 'Ảnh tham chiếu'); fs.mkdirSync(folder);
    const ids = ['CHAR-HANK-1', 'CHAR-TESSA-1', 'CHAR-NORA-1', 'CHAR-CYNTHIA-1', 'CHAR-PAIGE-1', 'CHAR-BRENDA-1', 'CHAR-DANIEL-1', 'CHAR-OWEN-1', 'CHAR-RUBY-1', 'CHAR-SAM-1', 'LOC-27'], mediaByContent = new Map();
    for (const id of ids) { const bytes = Buffer.concat([pixel, Buffer.from(id)]); fs.writeFileSync(path.join(folder, `${id}.png`), bytes); mediaByContent.set(bytes.toString('base64'), `media-${id}`); }
    const utils = require(path.join(root, 'utils'));
    utils.getCreditStatusLogic = async () => ({ credits: 100 });
    utils.saveAccounts({ ultra_beta: { name: 'ultra_beta', type: 'ultra', credits: 500, status: 'ready', cookie: 'SID=fixture' } }, true);
    utils.saveSettings({ save_path: path.join(root, 'out'), download_mode: 'manual' });
    const logic = require(path.join(root, 'logic')), uploads = [], calls = [];
    logic.uploadImageBananaProLogic = async b64 => { const id = mediaByContent.get(b64); assert.ok(id, 'uploaded bytes come from a reference file'); uploads.push(id); return id; };
    logic.generateVideoLogic = async (...args) => { calls.push({ prompt: args[0], acc: args[3], image: args[4], refs: args[11], model: args[13], duration: args[14] }); return { success: true, media: [{ url: 'https://flow-content.google/video/fixture', type: 'video' }] }; };
    const { app } = require(path.join(root, 'server'));
    const server = app.listen(0, '127.0.0.1'); await new Promise(resolve => server.once('listening', resolve));
    let browser;
    t.after(async () => { if (browser) await browser.close(); server.closeAllConnections(); await new Promise(resolve => server.close(resolve)); removeTemp(root, 'vidora-ref-ui-'); });
    const { chromium } = require('playwright-core');
    browser = await chromium.launch({ executablePath: 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe', headless: true });
    const page = await browser.newPage({ viewport: { width: 1440, height: 1000 } });
    const pageErrors = []; page.on('pageerror', error => pageErrors.push(error.message));
    const dialogs = []; page.on('dialog', dialog => { dialogs.push(dialog.message()); dialog.accept(); });
    await page.goto(`http://127.0.0.1:${server.address().port}`); await page.waitForFunction(() => document.querySelectorAll('#active-account option').length === 2);
    await page.selectOption('#active-account', 'ultra_beta');
    assert.equal(await page.locator('#ref-folder-section').isHidden(), true, 'folder picker only shows for image-to-video');
    await page.click('[data-mode="video"]'); assert.equal(await page.locator('#ref-folder-section').isVisible(), true);
    await page.selectOption('#video-model', 'omi-1.2');
    await page.setInputFiles('#prompt-file', { name: 'all-video-prompts.xlsx', mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', buffer: workbook([
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)'],
        ['1', 'Gate scene', 'CHAR-HANK-1; CHAR-TESSA-1; LOC-27', '9'],
        ['2', 'Missing scene', 'CHAR-TESSA-1; CHAR-WALT-1; LOC-1', '13'],
        ['3', 'Crowd scene', 'CHAR-CYNTHIA-1; CHAR-NORA-1; CHAR-TESSA-1; CHAR-HANK-1; CHAR-PAIGE-1; CHAR-BRENDA-1; LOC-27', '13'],
        ['4', 'Too many', 'CHAR-CYNTHIA-1; CHAR-NORA-1; CHAR-TESSA-1; CHAR-HANK-1; CHAR-PAIGE-1; CHAR-BRENDA-1; CHAR-DANIEL-1; CHAR-OWEN-1; CHAR-RUBY-1; CHAR-SAM-1; LOC-27', '20']
    ]) });
    await page.waitForFunction(() => document.querySelector('#prompt-rule').textContent.startsWith('4 ô'));
    assert.equal(await page.locator('#upload-area').isHidden(), true, 'manual images are not used for segments with Reference IDs');
    await page.fill('#ref-folder-path', folder); await page.click('#check-ref-folder');
    await page.waitForFunction(() => document.querySelector('#ref-folder-status').textContent.includes('segment'));
    const status = await page.locator('#ref-folder-status').textContent();
    assert.ok(status.includes('11 ảnh trong thư mục · 4 segment · 2 đủ ảnh · 2 chưa gửi được.'), status);
    assert.ok(status.includes('CHAR-WALT-1, LOC-1'), status);
    assert.equal(calls.length, 0, 'checking does not submit anything');
    await page.click('#generate'); await page.waitForFunction(() => document.querySelector('#stat-success').textContent === '2');
    assert.equal(dialogs.length, 1); assert.ok(dialogs[0].includes('2/4 segment'), dialogs[0]);
    assert.deepEqual(calls.map(c => c.prompt), ['Gate scene', 'Crowd scene']);
    assert.ok(calls.every(c => c.acc === 'ultra_beta' && c.model === 'omi-1.2')); assert.deepEqual(calls.map(c => c.duration), [10, 15], 'script 9s → 10s, 13s → 15s');
    assert.ok((await page.locator('#duration-hint').textContent()).includes('1 cảnh dài hơn 15s → 15s'));
    assert.deepEqual(calls.map(c => [c.image, ...c.refs]), [
        ['media-CHAR-HANK-1', 'media-CHAR-TESSA-1', 'media-LOC-27'],
        ['media-CHAR-CYNTHIA-1', 'media-CHAR-NORA-1', 'media-CHAR-TESSA-1', 'media-CHAR-HANK-1', 'media-CHAR-PAIGE-1', 'media-CHAR-BRENDA-1', 'media-LOC-27']
    ]);
    assert.equal(new Set(uploads).size, 7, 'only the 7 images of the sent segments are uploaded; the 11-image segment (Omi 1.2 takes 10) uploads nothing');
    assert.ok((await page.locator('#ref-folder-status').textContent()).includes('2 chưa gửi được'));
    assert.ok((await page.locator('#input-hint').textContent()).includes('tối đa 10 ảnh'));
    assert.ok((await page.locator('#tasks').textContent()).includes('Segment 3'));
    // Veo keeps its 3-image limit, so only the 3-image segment stays ready.
    await page.selectOption('#video-model', 'veo_3_lite'); await page.click('#check-ref-folder');
    await page.waitForFunction(() => document.querySelector('#ref-folder-status').textContent.includes('1 đủ ảnh'));
    // Editing the prompt text leaves reference mode and returns to manual images.
    await page.fill('#prompts', 'Typed prompt'); assert.equal(await page.locator('#upload-area').isVisible(), true);
    assert.deepEqual(pageErrors, []);
});
test('backend caps component images per video: Omi 1.2 10, Veo 3', () => {
    const scope = require('./studioScope'), accounts = { ultra_beta: { type: 'ultra' } };
    const request = (videoModel, n) => ({ prompt: 'p', mode: 'image-to-video', videoModel, videoDuration: videoModel === 'omi-1.2' ? 15 : 8, image: 'm0', image_b64s: Array.from({ length: n - 1 }, (_, i) => `m${i + 1}`) });
    assert.doesNotThrow(() => scope.validate('/generate-video', request('omi-1.2', 10), 'ultra_beta', accounts));
    assert.throws(() => scope.validate('/generate-video', request('omi-1.2', 11), 'ultra_beta', accounts), e => e.code === 'TOO_MANY_IMAGES' && /tối đa 10/.test(e.message));
    const durations = require('./public/videoDurations');
    assert.deepEqual(['omi-1.2', 'omni-1.2', 'omi', 'veo_3_lite', 'veo_3_1_t2v_lite_low_priority'].map(durations.maxImages), [10, 10, 7, 3, 3]);
    assert.doesNotThrow(() => scope.validate('/generate-video', request('veo_3_lite', 3), 'ultra_beta', accounts));
    assert.throws(() => scope.validate('/generate-video', request('veo_3_lite', 4), 'ultra_beta', accounts), e => e.code === 'TOO_MANY_IMAGES' && /tối đa 3/.test(e.message));
});
test('Reference IDs are read from the start of file names, including suffixed names and subfolders', t => {
    assert.equal(references.fileId('CHAR-TESSA-1.png'), 'CHAR-TESSA-1');
    assert.equal(references.fileId('LOC-10_19cbd94e.jpg'), 'LOC-10');
    assert.equal(references.fileId('LOC-1_8b9ad797.jpg'), 'LOC-1');
    assert.equal(references.fileId('char-jamal-2 (1).png'), 'CHAR-JAMAL-2');
    assert.equal(references.fileId('Clubhouse_entry_reference_sheet_81290e9d.jpg'), null);
    const dir = tempDir('vidora-refs-nested-');
    t.after(() => removeTemp(dir, 'vidora-refs-nested-'));
    fs.mkdirSync(path.join(dir, 'Nhân vật')); fs.mkdirSync(path.join(dir, 'Bối cảnh'));
    for (const name of ['Nhân vật/CHAR-TESSA-1.png', 'Bối cảnh/LOC-1_8b9ad797.jpg', 'Bối cảnh/LOC-10_19cbd94e.jpg', 'Bối cảnh/LOC-10.png', 'Bối cảnh/Kitchen_reference.jpg']) fs.writeFileSync(path.join(dir, name), pixel);
    const scan = references.scan(dir);
    assert.deepEqual(Object.keys(scan.images).sort(), ['CHAR-TESSA-1', 'LOC-1', 'LOC-10']);
    assert.equal(scan.images['LOC-10'].name, path.join('Bối cảnh', 'LOC-10.png'), 'an exact "<ID>.ext" name wins over a suffixed duplicate');
    assert.deepEqual(scan.unrecognized, [path.join('Bối cảnh', 'Kitchen_reference.jpg')]);
});
