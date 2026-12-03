const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const XLSX = require('xlsx');
const express = require('express');
const scanner = require('./projectScanner');

const PREFIX = 'vidora-project-';
function tempDir() { return fs.mkdtempSync(path.join(os.tmpdir(), PREFIX)); }
function removeTemp(dir) { const target = path.resolve(dir); assert.ok(target.startsWith(path.resolve(os.tmpdir()) + path.sep) && path.basename(target).startsWith(PREFIX)); fs.rmSync(target, { recursive: true, force: true }); }
function sheet(file, name, rows) {
    const book = XLSX.utils.book_new();
    XLSX.utils.book_append_sheet(book, XLSX.utils.aoa_to_sheet(rows), name);
    require('./fileRetry').retry(() => fs.writeFileSync(file, XLSX.write(book, { type: 'buffer', bookType: 'xlsx' })));
}
const SCENES = [['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)'], [1, 'Scene one', 'CHAR-A-1; LOC-1', 15], [2, 'Scene two', 'CHAR-B-1', 10]];
const REFS = [['STT', 'Reference ID', 'Prompt tạo reference'], [1, 'CHAR-A-1', 'Portrait A'], [2, 'CHAR-B-1', 'Portrait B'], [3, 'LOC-1', 'Room']];
// Same layout as a real project folder (IDEA 21).
function project(dir, { withFolders = true } = {}) {
    sheet(path.join(dir, 'all-video-prompts.xlsx'), 'video-prompts', SCENES);
    sheet(path.join(dir, 'reference-prompts.xlsx'), 'reference-prompts', REFS);
    sheet(path.join(dir, 'voice-overlay.xlsx'), 'voice-overlay', [['ID segment', 'Nội dung thoại tạo ngoài'], ['E01-31', 'Hello']]);
    fs.writeFileSync(path.join(dir, 'reference-id-list.txt'), '1. CHAR-A-1\n2. CHAR-B-1\n3. LOC-1\n');
    fs.writeFileSync(path.join(dir, 'reference-prompts.txt'), '1. Portrait A');
    fs.writeFileSync(path.join(dir, 'FINAL_VIDEO_PROMPTS.txt'), '1. Scene one');
    fs.writeFileSync(path.join(dir, 'Kịch bản.docx'), 'docx');
    if (withFolders) for (const name of ['Ảnh tham chiếu', 'Ảnh chờ duyệt', 'Videos']) fs.mkdirSync(path.join(dir, name));
    return dir;
}

test('project scan finds every part of a project laid out like IDEA 21', t => {
    const dir = project(tempDir());
    t.after(() => removeTemp(dir));
    const m = scanner.scan(dir);
    assert.equal(m.ready, true);
    assert.deepEqual(m.missingRequired, []);
    const rel = Object.fromEntries(Object.values(m.items).map(i => [i.key, i.relative]));
    assert.deepEqual(rel, {
        videoPrompts: 'all-video-prompts.xlsx', referencePrompts: 'reference-prompts.xlsx', referenceIdList: 'reference-id-list.txt',
        referencePromptsText: 'reference-prompts.txt', videoPromptsText: 'FINAL_VIDEO_PROMPTS.txt', script: 'Kịch bản.docx',
        voice: 'voice-overlay.xlsx', referenceDir: 'Ảnh tham chiếu', pendingDir: 'Ảnh chờ duyệt', videosDir: 'Videos'
    });
    assert.equal(m.items.videoPrompts.info.count, 2);
    assert.equal(m.items.referencePrompts.info.count, 3);
    assert.ok(Object.values(m.items).every(i => i.source === 'auto' && !i.ambiguous));
});

test('sheets are recognised by their columns, not by file name', t => {
    const dir = tempDir();
    t.after(() => removeTemp(dir));
    sheet(path.join(dir, 'tap 1.xlsx'), 'Sheet1', SCENES);
    sheet(path.join(dir, 'anh.xlsx'), 'Sheet1', REFS);
    fs.mkdirSync(path.join(dir, 'reference images'));
    const m = scanner.scan(dir);
    assert.equal(m.items.videoPrompts.relative, 'tap 1.xlsx');
    assert.equal(m.items.referencePrompts.relative, 'anh.xlsx');
    assert.equal(m.items.referenceDir.relative, 'reference images');
});

test('missing required parts block the project and name what is missing', t => {
    const dir = tempDir();
    t.after(() => removeTemp(dir));
    sheet(path.join(dir, 'reference-prompts.xlsx'), 'reference-prompts', REFS);
    const m = scanner.scan(dir);
    assert.equal(m.ready, false);
    assert.deepEqual(m.missingRequired.map(i => i.key), ['videoPrompts', 'referenceDir']);
    assert.equal(m.items.videoPrompts.path, null);
    assert.throws(() => scanner.scan(path.join(dir, 'nope')), /Không mở được/);
    assert.throws(() => scanner.scan(''), /Chưa chọn/);
});

test('two scene sheets are reported as ambiguous with both candidates', t => {
    const dir = project(tempDir());
    t.after(() => removeTemp(dir));
    fs.mkdirSync(path.join(dir, 'old'));
    sheet(path.join(dir, 'old', 'video-prompts-v1.xlsx'), 'video-prompts', SCENES);
    const m = scanner.scan(dir);
    assert.equal(m.items.videoPrompts.ambiguous, true);
    assert.equal(m.items.videoPrompts.relative, 'all-video-prompts.xlsx', 'shallower file is the default');
    assert.deepEqual(m.items.videoPrompts.candidates.map(c => c.relative), ['all-video-prompts.xlsx', path.join('old', 'video-prompts-v1.xlsx')]);
});

test('folders kept by the app (_loi, _cu, .vidora) are never scanned as project parts', t => {
    const dir = project(tempDir());
    t.after(() => removeTemp(dir));
    fs.mkdirSync(path.join(dir, 'Ảnh tham chiếu', '_loi'));
    sheet(path.join(dir, 'Ảnh tham chiếu', '_loi', 'video-prompts.xlsx'), 'video-prompts', SCENES);
    fs.mkdirSync(path.join(dir, 'Ảnh tham chiếu', 'Videos'));
    const m = scanner.scan(dir);
    assert.equal(m.items.videoPrompts.candidates.length, 1);
    assert.equal(m.items.referenceDir.candidates.length, 1);
});

test('a path picked by hand wins, is stored relative in .vidora/project.json and can be cleared', t => {
    const dir = project(tempDir());
    t.after(() => removeTemp(dir));
    fs.mkdirSync(path.join(dir, 'ref2'));
    let m = scanner.setPath(dir, 'referenceDir', path.join(dir, 'ref2'));
    assert.equal(m.items.referenceDir.source, 'manual');
    assert.equal(m.items.referenceDir.relative, 'ref2');
    assert.deepEqual(JSON.parse(fs.readFileSync(path.join(dir, '.vidora', 'project.json'), 'utf8')).paths, { referenceDir: 'ref2' });
    assert.throws(() => scanner.setPath(dir, 'videoPrompts', path.join(dir, 'reference-prompts.xlsx')), /không phải danh sách cảnh/);
    assert.throws(() => scanner.setPath(dir, 'referenceDir', path.join(dir, 'missing')), /Không tìm thấy thư mục/);
    assert.throws(() => scanner.setPath(dir, 'bogus', dir), /không hợp lệ/);
    // A hand-picked folder that later disappears is reported, not silently replaced.
    fs.rmdirSync(path.join(dir, 'ref2'));
    m = scanner.scan(dir);
    assert.equal(m.items.referenceDir.source, 'manual-missing');
    assert.equal(m.ready, false);
    m = scanner.setPath(dir, 'referenceDir', null);
    assert.equal(m.items.referenceDir.source, 'auto');
    assert.equal(m.ready, true);
});

test('opening a project creates only the missing standard folders and keeps files untouched', t => {
    const dir = project(tempDir(), { withFolders: false });
    const data = tempDir();
    t.after(() => { removeTemp(dir); removeTemp(data); });
    fs.mkdirSync(path.join(dir, 'Videos'));
    fs.writeFileSync(path.join(dir, 'Videos', '001.mp4'), 'video');
    const recent = new scanner.RecentProjects(path.join(data, 'recent-projects.json'));
    const m = scanner.open(dir, recent);
    assert.deepEqual(m.created.sort(), ['Ảnh chờ duyệt', 'Ảnh tham chiếu'].sort());
    assert.equal(m.ready, true);
    assert.equal(fs.readFileSync(path.join(dir, 'Videos', '001.mp4'), 'utf8'), 'video');
    assert.deepEqual(scanner.open(dir, recent).created, [], 'second open creates nothing');
    assert.equal(recent.list().length, 1, 'reopening does not duplicate the recent entry');
    assert.equal(recent.list()[0].exists, true);
});

test('project settings keep only known fields', t => {
    const dir = project(tempDir());
    t.after(() => removeTemp(dir));
    scanner.saveSettings(dir, { videoModel: 'omi-1.2', videoThreads: 5, accounts: ['a'], cookie: 'SID=secret' });
    const saved = scanner.saveSettings(dir, { videoThreads: 3 });
    assert.deepEqual(saved, { videoModel: 'omi-1.2', videoThreads: 3, accounts: ['a'] });
    assert.deepEqual(scanner.scan(dir).settings, saved);
});

test('project API: open, scan, set-path, settings and recent list', async t => {
    const dir = project(tempDir(), { withFolders: false });
    const data = tempDir();
    const app = express(); app.use(express.json());
    let dialogAnswer = null;
    scanner.install(app, { getDialog: () => async () => dialogAnswer, dataDir: data });
    const server = app.listen(0, '127.0.0.1'); await new Promise(r => server.once('listening', r));
    t.after(async () => { server.closeAllConnections(); await new Promise(r => server.close(r)); removeTemp(dir); removeTemp(data); });
    const base = `http://127.0.0.1:${server.address().port}`;
    const post = (url, body) => fetch(base + url, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body) }).then(async r => ({ status: r.status, ...(await r.json()) }));
    let r = await post('/api/project/open', { path: dir });
    assert.equal(r.success, true); assert.equal(r.ready, true); assert.equal(r.created.length, 3);
    r = await post('/api/project/open', { path: path.join(dir, 'missing') });
    assert.equal(r.status, 400); assert.match(r.error, /Không mở được/);
    fs.mkdirSync(path.join(dir, 'other refs'));
    dialogAnswer = path.join(dir, 'other refs');
    r = await post('/api/project/choose-path', { root: dir, key: 'referenceDir' });
    assert.equal(r.items.referenceDir.relative, 'other refs');
    r = await post('/api/project/set-path', { root: dir, key: 'referenceDir', path: null });
    assert.equal(r.items.referenceDir.source, 'auto');
    dialogAnswer = null;
    r = await post('/api/project/choose', {});
    assert.equal(r.canceled, true);
    r = await post('/api/project/settings', { root: dir, settings: { videoModel: 'omi-1.2' } });
    assert.deepEqual(r.settings, { videoModel: 'omi-1.2' });
    r = await post('/api/project/scan', { path: dir });
    assert.equal(r.settings.videoModel, 'omi-1.2');
    r = await fetch(base + '/api/project/recent').then(x => x.json());
    assert.deepEqual(r.projects.map(p => p.path), [path.resolve(dir)]);
});

test('a "phim" folder is offered as a video folder; Videos stays the default until "Lưu video vào" picks phim', t => {
    const dir = tempDir(); t.after(() => removeTemp(dir));
    project(dir);
    fs.mkdirSync(path.join(dir, 'phim'));
    fs.mkdirSync(path.join(dir, 'Ảnh tham chiếu', 'phim')); // nested: not a project video folder
    let m = scanner.scan(dir);
    assert.equal(m.items.videosDir.relative, 'Videos');
    assert.deepEqual(m.items.videosDir.candidates.map(c => c.relative), ['Videos', 'phim']);
    assert.equal(m.items.videosDir.ambiguous, false, 'no "cần chọn" warning: Videos is the default');
    m = scanner.setPath(dir, 'videosDir', path.join(dir, 'phim'));
    assert.equal(m.items.videosDir.relative, 'phim');
    assert.equal(m.items.videosDir.source, 'manual');
    assert.equal(m.items.videosDir.ambiguous, false);
});

test('a project with only a "phim" folder saves videos there and gets no extra Videos folder', t => {
    const dir = tempDir(); t.after(() => removeTemp(dir));
    project(dir, { withFolders: false });
    fs.mkdirSync(path.join(dir, 'phim'));
    const created = scanner.ensureFolders(dir);
    assert.ok(!created.includes('Videos'));
    assert.equal(scanner.scan(dir).items.videosDir.relative, 'phim');
});
