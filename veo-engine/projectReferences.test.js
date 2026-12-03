const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const XLSX = require('xlsx');
const express = require('express');
const refs = require('./projectReferences');
const referenceFolder = require('./referenceFolder');
const projectJobs = require('./projectJobs');

const PREFIX = 'vidora-refs2-';
const pixel = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aifoAAAAASUVORK5CYII=', 'base64');
function tempDir() { return fs.mkdtempSync(path.join(os.tmpdir(), PREFIX)); }
function removeTemp(dir) { const target = path.resolve(dir); assert.ok(target.startsWith(path.resolve(os.tmpdir()) + path.sep) && path.basename(target).startsWith(PREFIX)); fs.rmSync(target, { recursive: true, force: true }); }
function sheet(file, name, rows) { const book = XLSX.utils.book_new(); XLSX.utils.book_append_sheet(book, XLSX.utils.aoa_to_sheet(rows), name); require('./fileRetry').retry(() => fs.writeFileSync(file, XLSX.write(book, { type: 'buffer', bookType: 'xlsx' }))); }
function image(file, label, ageSeconds = 0) {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, Buffer.concat([pixel, Buffer.from(label || path.basename(file))]));
    const time = new Date(Date.now() - ageSeconds * 1000); fs.utimesSync(file, time, time);
    return file;
}
// CHAR-A-1 approved, CHAR-B-1 only pending, LOC-1 missing; PROP-9 is only used by a scene.
function project(t) {
    const dir = tempDir();
    t.after(() => removeTemp(dir));
    sheet(path.join(dir, 'all-video-prompts.xlsx'), 'video-prompts', [
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)', 'Tóm tắt segment (tiếng Việt)'],
        [1, 'Scene one', 'CHAR-A-1; LOC-1', 15, 'Cảnh 1'], [2, 'Scene two', 'CHAR-A-1; CHAR-B-1', 10, 'Cảnh 2'], [3, 'Scene three', 'PROP-9', 8, 'Cảnh 3']
    ]);
    sheet(path.join(dir, 'reference-prompts.xlsx'), 'reference-prompts', [
        ['STT', 'Reference ID', 'Prompt tạo reference', 'Chú thích ID nhân vật'],
        [1, 'CHAR-A-1', 'Portrait A', 'A = Anna'], [2, 'CHAR-B-1', 'Portrait B', 'B = Ben'], [3, 'LOC-1', 'Room', '']
    ]);
    const ref = path.join(dir, 'Ảnh tham chiếu'), pending = path.join(dir, 'Ảnh chờ duyệt');
    fs.mkdirSync(ref); fs.mkdirSync(pending); fs.mkdirSync(path.join(dir, 'Videos'));
    image(path.join(ref, 'CHAR-A-1.png'), 'a-old', 100);
    image(path.join(pending, 'CHAR-B-1.jpg'), 'b-pending', 50);
    image(path.join(ref, 'notes.png'), 'no id');
    return { dir, ref, pending };
}
const byId = (dir, id) => refs.list(dir).references.find(r => r.id === id);

test('reference list: sheet order, scene usage, status and counts', t => {
    const { dir } = project(t);
    const out = refs.list(dir);
    assert.deepEqual(out.references.map(r => [r.id, r.status, r.uses]), [['CHAR-A-1', 'ready', 2], ['CHAR-B-1', 'pending', 1], ['LOC-1', 'missing', 1], ['PROP-9', 'missing', 1]]);
    assert.deepEqual(out.counts, { total: 4, ready: 1, pending: 1, missing: 2, flagged: 0 });
    assert.equal(byId(dir, 'CHAR-A-1').note, 'A = Anna');
    assert.equal(byId(dir, 'CHAR-A-1').prompt, 'Portrait A');
    assert.deepEqual(byId(dir, 'CHAR-A-1').scenes, ['001', '002']);
    assert.deepEqual(out.unmatched.map(u => u.name), ['notes.png']);
    // Pending images count as "already has an image": only LOC-1 and PROP-9 get generated.
    assert.deepEqual(refs.missing(dir).map(r => r.id), ['LOC-1', 'PROP-9']);
});

test('the newest approved version is used; a pinned one wins; app folders are skipped', t => {
    const { dir, ref } = project(t);
    const newer = image(path.join(ref, 'CHAR-A-1_(1).png'), 'a-new', 10);
    image(path.join(ref, '_loi', 'CHAR-A-1__x.png'), 'error copy', 0);
    image(path.join(ref, '_cu', 'CHAR-A-1__y.png'), 'old copy', 0);
    let a = byId(dir, 'CHAR-A-1');
    assert.equal(a.active.path, newer);
    assert.equal(a.versions.length, 2, '_loi/_cu copies are not versions');
    refs.pin(dir, 'CHAR-A-1', path.join(ref, 'CHAR-A-1.png'));
    assert.equal(byId(dir, 'CHAR-A-1').active.name, 'CHAR-A-1.png');
    assert.equal(refs.activeImages(dir)['CHAR-A-1'], path.join(ref, 'CHAR-A-1.png'));
    assert.throws(() => refs.pin(dir, 'CHAR-A-1', path.join(ref, '_loi', 'CHAR-A-1__x.png')), /ảnh đã duyệt/);
    refs.pin(dir, 'CHAR-A-1', null);
    assert.equal(byId(dir, 'CHAR-A-1').active.path, newer);
    // The plain folder scan used by video runs follows the same rules.
    const folderScan = referenceFolder.scan(ref);
    assert.equal(folderScan.images['CHAR-A-1'].path, newer);
});

test('approve moves a pending image into the reference folder; an existing good image needs confirmation and goes to _cu', t => {
    const { dir, ref, pending } = project(t);
    let r = refs.approve(dir, path.join(pending, 'CHAR-B-1.jpg'));
    assert.equal(r.success, true); assert.equal(r.path, path.join(ref, 'CHAR-B-1.jpg'));
    assert.equal(byId(dir, 'CHAR-B-1').status, 'ready');
    const second = image(path.join(pending, 'CHAR-A-1.png'), 'a-candidate');
    r = refs.approve(dir, second);
    assert.equal(r.needsConfirm, true);
    assert.ok(fs.existsSync(second) && fs.existsSync(path.join(ref, 'CHAR-A-1.png')), 'nothing moved without confirmation');
    r = refs.approve(dir, second, { confirm: true });
    assert.equal(r.success, true);
    assert.match(path.relative(ref, r.movedOld), /^_cu[\\/]CHAR-A-1__\d{8}-\d{6}\.png$/);
    assert.equal(fs.readFileSync(path.join(ref, 'CHAR-A-1.png')).subarray(pixel.length).toString(), 'a-candidate');
    assert.throws(() => refs.approve(dir, path.join(ref, 'CHAR-A-1.png')), /chờ duyệt/);
});

test('approveMany: "Duyệt đã chọn" replaces images without asking, skips extra copies of the same ID and reports bad files', t => {
    const { dir, ref, pending } = project(t);
    const aNew = image(path.join(pending, 'CHAR-A-1.png'), 'a-new', 10);
    const aOther = image(path.join(pending, 'CHAR-A-1_2.png'), 'a-other', 20);
    const r = refs.approveMany(dir, [aNew, path.join(pending, 'CHAR-B-1.jpg'), aOther, path.join(ref, 'notes.png')]);
    assert.deepEqual(r.approved.map(a => a.id), ['CHAR-A-1', 'CHAR-B-1']);
    assert.equal(r.skipped.length, 1); assert.equal(r.skipped[0].id, 'CHAR-A-1');
    assert.equal(r.errors.length, 1, 'a file outside the pending folder is reported, not thrown');
    assert.match(path.relative(ref, r.approved[0].movedOld), /^_cu[\\/]/);
    assert.equal(fs.readFileSync(path.join(ref, 'CHAR-A-1.png')).subarray(pixel.length).toString(), 'a-new');
    assert.ok(fs.existsSync(path.join(pending, '_bo', 'CHAR-A-1_2.png')), 'the other copy is set aside in _bo');
    assert.equal(byId(dir, 'CHAR-B-1').status, 'ready');
    assert.throws(() => refs.approveMany(dir, []), /Chưa chọn/);
});

test('approveMany "all" approves the newest pending copy of every ID', t => {
    const { dir, ref, pending } = project(t);
    image(path.join(pending, 'CHAR-A-1_old.png'), 'a-older', 40);
    image(path.join(pending, 'CHAR-A-1_new.png'), 'a-newest', 5);
    image(path.join(pending, 'LOC-1.png'), 'loc', 5);
    const r = refs.approveMany(dir, 'all');
    assert.deepEqual(r.approved.map(a => a.id).sort(), ['CHAR-A-1', 'CHAR-B-1', 'LOC-1']);
    assert.equal(fs.readFileSync(byId(dir, 'CHAR-A-1').active.path).subarray(pixel.length).toString(), 'a-newest');
    assert.equal(refs.list(dir).counts.pending, 0);
    assert.ok(fs.existsSync(path.join(pending, '_bo', 'CHAR-A-1_old.png')));
});

test('a flagged image stays in use until a new image is approved, then moves to _loi with its error code', t => {
    const { dir, ref, pending } = project(t);
    refs.flag(dir, 'CHAR-A-1', { type: 'celebrity', code: 'PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED', scenes: ['002'] });
    refs.flag(dir, 'CHAR-A-1', { type: 'celebrity', scenes: ['005'] });
    let a = byId(dir, 'CHAR-A-1');
    assert.equal(a.status, 'flagged');
    assert.equal(a.flag.label, 'Người nổi tiếng');
    assert.deepEqual(a.flag.scenes, ['002', '005']);
    assert.equal(a.flag.code, 'PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED', 'earlier code is kept');
    assert.ok(fs.existsSync(path.join(ref, 'CHAR-A-1.png')), 'flagging does not move the image');
    assert.equal(refs.activeImages(dir)['CHAR-A-1'], path.join(ref, 'CHAR-A-1.png'));
    // Fix the prompt, make a new image, approve it: no confirmation, old image goes to _loi.
    refs.savePrompt(dir, 'CHAR-A-1', 'Portrait A, ordinary face, freckles');
    assert.equal(byId(dir, 'CHAR-A-1').prompt, 'Portrait A, ordinary face, freckles');
    const fresh = image(path.join(pending, 'CHAR-A-1.png'), 'a-fixed');
    const r = refs.approve(dir, fresh);
    assert.equal(r.success, true);
    assert.match(path.relative(ref, r.movedOld), /^_loi[\\/]CHAR-A-1__\d{8}-\d{6}__PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED\.png$/);
    a = byId(dir, 'CHAR-A-1');
    assert.equal(a.status, 'ready'); assert.equal(a.flag, null); assert.equal(a.versions.length, 1);
    assert.equal(fs.readFileSync(a.active.path).subarray(pixel.length).toString(), 'a-fixed');
    assert.equal(fs.readdirSync(path.join(ref, '_loi')).length, 1);
    const history = refs.readState(dir).history.map(h => h.action);
    assert.deepEqual(history, ['flag', 'flag', 'to-error', 'approve']);
});

test('reject keeps the image in _bo; upload approves the user image; prompts keep their history', t => {
    const { dir, ref, pending } = project(t);
    let r = refs.reject(dir, path.join(pending, 'CHAR-B-1.jpg'));
    assert.ok(fs.existsSync(path.join(pending, '_bo', 'CHAR-B-1.jpg')));
    assert.equal(byId(dir, 'CHAR-B-1').status, 'missing');
    r = refs.upload(dir, 'loc-1', { name: 'room.webp', base64: pixel.toString('base64') });
    assert.equal(r.success, true); assert.equal(r.path, path.join(ref, 'LOC-1.webp'));
    r = refs.upload(dir, 'CHAR-A-1', { name: 'a.png', base64: pixel.toString('base64') });
    assert.equal(r.needsConfirm, true, 'uploading over a good image asks first');
    assert.throws(() => refs.upload(dir, 'bad id', { name: 'x.png', base64: 'AA' }), /không hợp lệ/);
    assert.throws(() => refs.upload(dir, 'LOC-1', { name: 'x.gif', base64: 'AA' }), /Chỉ nhận ảnh/);
    refs.savePrompt(dir, 'LOC-1', 'Room v2'); refs.savePrompt(dir, 'LOC-1', 'Room v3');
    const loc = byId(dir, 'LOC-1');
    assert.equal(loc.prompt, 'Room v3'); assert.equal(loc.sheetPrompt, 'Room'); assert.equal(loc.promptHistory.length, 2);
    assert.throws(() => refs.savePrompt(dir, 'LOC-1', '  '), /trống/);
    assert.throws(() => refs.flag(dir, 'NOPE-1', {}), /Không có Reference ID/);
});

test('project reference jobs only make missing IDs and save into the pending folder without overwriting', async t => {
    const { dir, pending } = project(t);
    assert.throws(() => projectJobs.prepare('/generate-image-pro', { prompt: 'x', project: { root: dir, kind: 'reference', id: 'CHAR-B-1' } }), /REFERENCE_EXISTS/);
    assert.throws(() => projectJobs.prepare('/generate-video', { prompt: 'x', project: { root: dir, kind: 'reference', id: 'LOC-1' } }), /Banana/);
    assert.equal(projectJobs.prepare('/generate-image-pro', { prompt: 'x' }), null);
    const job = projectJobs.prepare('/generate-image-pro', { prompt: 'Room', project: { root: dir, kind: 'reference', id: 'loc-1' } });
    assert.equal(job.data.project, undefined); assert.equal(job.data.segment, 'LOC-1');
    const result = await job.finish({ success: true, media: [{ url: `data:image/png;base64,${pixel.toString('base64')}` }] }, 'acc');
    assert.deepEqual(result.project.saved, [path.join(pending, 'LOC-1.png')]);
    assert.equal(byId(dir, 'LOC-1').status, 'pending');
    // "Tạo lại AI" (force) for an ID that has an image saves a new numbered file.
    const again = projectJobs.prepare('/generate-image-pro', { prompt: 'Room', project: { root: dir, kind: 'reference', id: 'LOC-1', force: true } });
    const second = await again.finish({ success: true, media: [{ url: `data:image/png;base64,${pixel.toString('base64')}` }] }, 'acc');
    assert.deepEqual(second.project.saved, [path.join(pending, 'LOC-1_(1).png')]);
    assert.equal(byId(dir, 'LOC-1').pending.length, 2);
});

test('reference API routes and project file preview', async t => {
    const { dir, pending } = project(t);
    const app = express(); app.use(express.json({ limit: '5mb' }));
    refs.install(app);
    const server = app.listen(0, '127.0.0.1'); await new Promise(r => server.once('listening', r));
    t.after(() => { server.closeAllConnections(); return new Promise(r => server.close(r)); });
    const base = `http://127.0.0.1:${server.address().port}`;
    const post = (url, body) => fetch(base + url, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body) }).then(async r => ({ status: r.status, ...(await r.json()) }));
    let r = await post('/api/project/references', { root: dir });
    assert.equal(r.counts.total, 4);
    r = await post('/api/project/references/approve', { root: dir, file: path.join(pending, 'CHAR-B-1.jpg') });
    assert.equal(r.success, true);
    r = await post('/api/project/references/flag', { root: dir, id: 'CHAR-B-1', type: 'celebrity', scenes: ['002'] });
    assert.equal(r.flag.type, 'celebrity');
    r = await post('/api/project/references/approve', { root: dir, file: path.join(dir, 'all-video-prompts.xlsx') });
    assert.equal(r.status, 400);
    const ok = await fetch(`${base}/api/project/file?root=${encodeURIComponent(dir)}&file=${encodeURIComponent(path.join(dir, 'Ảnh tham chiếu', 'CHAR-A-1.png'))}`);
    assert.equal(ok.status, 200);
    const outside = await fetch(`${base}/api/project/file?root=${encodeURIComponent(dir)}&file=${encodeURIComponent(path.join(dir, 'all-video-prompts.xlsx'))}`);
    assert.equal(outside.status, 404);
    // thumb=1: a 360 px JPEG made once and kept in .vidora/thumbs (the grid never loads the original).
    const sharp = require('sharp');
    const big = path.join(dir, 'Ảnh tham chiếu', 'LOC-1.png');
    await sharp({ create: { width: 1200, height: 800, channels: 3, background: '#336699' } }).png().toFile(big);
    const thumbUrl = `${base}/api/project/file?root=${encodeURIComponent(dir)}&file=${encodeURIComponent(big)}&thumb=1`;
    const thumb = await fetch(thumbUrl);
    assert.equal(thumb.status, 200); assert.match(thumb.headers.get('content-type'), /jpeg/);
    const meta = await sharp(Buffer.from(await thumb.arrayBuffer())).metadata();
    assert.equal(meta.width, 360); assert.equal(meta.format, 'jpeg');
    assert.equal(fs.readdirSync(path.join(dir, '.vidora', 'thumbs')).filter(f => f.endsWith('.jpg')).length, 1);
    assert.equal((await fetch(thumbUrl)).status, 200);
    assert.equal(fs.readdirSync(path.join(dir, '.vidora', 'thumbs')).filter(f => f.endsWith('.jpg')).length, 1, 'made once');
});

test('names from REFERENCE BINDING are shown after the ID', t => {
    assert.deepEqual([...refs.bindingNames([{ prompt: "REFERENCE BINDING @CHAR-KAREN-1 = Karen (woman, 61 years old). @LOC-22 = Naomi's front porch. Authoritative identity reference." }, { prompt: '@LOC-22 = Other name. @PROP-3 = A brass key.' }])],
        [['CHAR-KAREN-1', 'Karen (woman, 61 years old)'], ['LOC-22', "Naomi's front porch"], ['PROP-3', 'A brass key']]);
    const { dir } = project(t);
    sheet(path.join(dir, 'all-video-prompts.xlsx'), 'video-prompts', [
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)', 'Tóm tắt segment (tiếng Việt)'],
        [1, 'REFERENCE BINDING @CHAR-A-1 = Anna (woman, 30). @LOC-1 = Old harbour pier. Scene.', 'CHAR-A-1; LOC-1', 8, 'Cảnh 1']
    ]);
    assert.equal(byId(dir, 'LOC-1').name, 'Old harbour pier');
    assert.equal(byId(dir, 'CHAR-A-1').name, 'Anna (woman, 30)');
    assert.equal(byId(dir, 'CHAR-B-1').name, '');
});

test('a remade image waits as a replacement; approving one copy replaces the image and sets the other copies aside', t => {
    const { dir, ref, pending } = project(t);
    assert.ok(byId(dir, 'CHAR-A-1').active);
    image(path.join(pending, 'CHAR-A-1.png'), 'new1', 20);
    image(path.join(pending, 'CHAR-A-1_(1).png'), 'new2', 10);
    let a = byId(dir, 'CHAR-A-1');
    assert.equal(a.status, 'pending'); assert.equal(a.replacing, true); assert.equal(a.pending.length, 2);
    assert.equal(refs.list(dir).counts.pending, 2, 'counted as waiting, not as done');
    const r = refs.approve(dir, path.join(pending, 'CHAR-A-1_(1).png'), { confirm: true });
    assert.equal(r.success, true); assert.equal(r.dropped.length, 1);
    a = byId(dir, 'CHAR-A-1');
    assert.equal(a.status, 'ready'); assert.equal(a.replacing, false); assert.equal(a.pending.length, 0); assert.equal(a.versions.length, 1);
    assert.equal(fs.readFileSync(a.active.path).subarray(pixel.length).toString(), 'new2');
    assert.ok(fs.readdirSync(path.join(ref, '_cu')).some(n => n.startsWith('CHAR-A-1__')));
    assert.ok(fs.readdirSync(path.join(pending, '_bo')).some(n => n.startsWith('CHAR-A-1')));
});

// Outfits CHAR-E-1/2/3: the base CHAR-E-1 owns the face; outfits are made from the base image.
function outfitProject(t) {
    const dir = tempDir();
    t.after(() => removeTemp(dir));
    sheet(path.join(dir, 'all-video-prompts.xlsx'), 'video-prompts', [
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)', 'Tóm tắt segment (tiếng Việt)'],
        [1, 'Scene one', 'CHAR-E-1; CHAR-E-2', 8, 'Cảnh 1'], [2, 'Scene two', 'CHAR-E-3; LOC-1', 8, 'Cảnh 2']
    ]);
    sheet(path.join(dir, 'reference-prompts.xlsx'), 'reference-prompts', [
        ['STT', 'Reference ID', 'Prompt tạo reference', 'Chú thích ID nhân vật'],
        [1, 'CHAR-E-1', 'Eleanor portrait', ''], [2, 'CHAR-E-2', 'Eleanor in a red dress', ''], [3, 'CHAR-E-3', 'Eleanor in armour', ''], [4, 'LOC-1', 'Room', '']
    ]);
    const ref = path.join(dir, 'Ảnh tham chiếu'), pending = path.join(dir, 'Ảnh chờ duyệt');
    fs.mkdirSync(ref); fs.mkdirSync(pending); fs.mkdirSync(path.join(dir, 'Videos'));
    return { dir, ref, pending };
}

test('outfit groups: CHAR-X-2/3 take the face from CHAR-X-1', async t => {
    const { dir, ref, pending } = outfitProject(t);
    const e1 = byId(dir, 'CHAR-E-1'), e2 = byId(dir, 'CHAR-E-2');
    assert.deepEqual(e1.variants, ['CHAR-E-2', 'CHAR-E-3']); assert.equal(e1.base, null);
    assert.equal(e2.base, 'CHAR-E-1'); assert.equal(byId(dir, 'LOC-1').base, null, 'only CHAR- IDs are grouped');
    // No base image yet: an outfit cannot be made (the face would differ).
    assert.throws(() => projectJobs.prepare('/generate-image-pro', { prompt: 'x', project: { root: dir, kind: 'reference', id: 'CHAR-E-2' } }), /BASE_IMAGE_MISSING/);
    // The base itself without a face picture: plain prompt, no reference image.
    let job = projectJobs.prepare('/generate-image-pro', { prompt: 'Eleanor portrait', project: { root: dir, kind: 'reference', id: 'CHAR-E-1' } });
    assert.equal(job.data.referencePaths, undefined); assert.equal(job.data.prompt, 'Eleanor portrait');
    // Base only waiting for Duyệt: outfits refuse (they must use the approved face).
    const first = image(path.join(pending, 'CHAR-E-1.png'), 'e1-pending', 200);
    assert.throws(() => projectJobs.prepare('/generate-image-pro', { prompt: 'x', project: { root: dir, kind: 'reference', id: 'CHAR-E-2' } }), /BASE_PENDING_REVIEW/);
    // Approved -> outfits use the approved base image.
    const approved = refs.approve(dir, first).path;
    job = projectJobs.prepare('/generate-image-pro', { prompt: 'Eleanor in a red dress', project: { root: dir, kind: 'reference', id: 'CHAR-E-2' } });
    assert.deepEqual(job.data.referencePaths, [approved]);
    assert.match(job.data.prompt, /^Eleanor in a red dress\n\nIMPORTANT: .*same person/);
    // A remade base waiting for Duyệt holds the outfits until it is approved or dropped.
    const remade = image(path.join(pending, 'CHAR-E-1.png'), 'e1-new', 10);
    assert.throws(() => projectJobs.prepare('/generate-image-pro', { prompt: 'x', project: { root: dir, kind: 'reference', id: 'CHAR-E-3' } }), /BASE_PENDING_REVIEW/);
    const newer = refs.approve(dir, remade, { confirm: true }).path;
    job = projectJobs.prepare('/generate-image-pro', { prompt: 'Eleanor in armour', project: { root: dir, kind: 'reference', id: 'CHAR-E-3' } });
    assert.deepEqual(job.data.referencePaths, [newer]);
});

test('face picture: stored on the base image, used to make the base, cleared on request', async t => {
    const { dir } = outfitProject(t);
    const face = { name: 'me.png', base64: pixel.toString('base64') };
    // Only the main image has a face picture: an outfit is refused.
    assert.throws(() => refs.setFace(dir, 'char-e-2', face), /chỉ ảnh chính CHAR-E-1/);
    const r = refs.setFace(dir, 'char-e-1', face);
    assert.equal(r.id, 'CHAR-E-1');
    const e1 = byId(dir, 'CHAR-E-1');
    assert.ok(e1.face && fs.existsSync(e1.face.path)); assert.equal(byId(dir, 'CHAR-E-2').face, null);
    assert.ok(e1.face.path.startsWith(path.join(path.resolve(dir), '.vidora', 'faces')));
    const job = projectJobs.prepare('/generate-image-pro', { prompt: 'Eleanor portrait', project: { root: dir, kind: 'reference', id: 'CHAR-E-1' } });
    assert.deepEqual(job.data.referencePaths, [e1.face.path]);
    assert.match(job.data.prompt, /Use the face from the attached reference image/);
    assert.throws(() => refs.setFace(dir, 'CHAR-E-1', { name: 'x.gif', base64: 'AA' }), /Ảnh mặt/);
    assert.throws(() => refs.setFace(dir, 'NOPE-1', face), /Không có Reference ID/);
    refs.clearFace(dir, 'CHAR-E-3');
    assert.equal(byId(dir, 'CHAR-E-1').face, null);
    assert.equal(projectJobs.prepare('/generate-image-pro', { prompt: 'p', project: { root: dir, kind: 'reference', id: 'CHAR-E-1', force: true } }).data.referencePaths, undefined);
});

// Another team's naming: main image CHAR-EZRA, outfits CHAR-EZRA-C02, -C03…; notes in
// "Thông tin nhân vật"; names as "the second reference image shows …".
test('outfits named CHAR-X-C02… belong to the main image CHAR-X', async t => {
    const dir = tempDir(); t.after(() => removeTemp(dir));
    sheet(path.join(dir, 'all-video-prompts.xlsx'), 'video-prompts', [
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)', 'Tóm tắt segment (tiếng Việt)'],
        [1, 'The first reference image shows the place; the second reference image shows Ezra, the finance man, a Black man in his thirties; the third reference image shows his hat. Copy.', 'LOC-BANK; CHAR-EZRA-C02; PROP-HAT', 8, 'Cảnh 1']
    ]);
    sheet(path.join(dir, 'reference-prompts.xlsx'), 'reference-prompts', [
        ['STT', 'Reference ID', 'Thông tin nhân vật (vai trò · tuổi · tính cách · quan hệ)', 'Prompt tạo reference'],
        [1, 'CHAR-EZRA', 'Vai trò: Nam chính', 'Ezra portrait'],
        [2, 'CHAR-EZRA-C02', '', 'OUTFIT VARIANT REFERENCE — the same person as the supplied reference image CHAR-EZRA, in a new outfit.'],
        [3, 'CHAR-EZRA-C03', '', 'Ezra in a suit'], [4, 'CHAR-JALEN', 'Vai phụ', 'Jalen portrait'], [5, 'LOC-BANK', '', 'Bank'], [6, 'PROP-HAT', '', 'Hat']
    ]);
    for (const d of ['Ảnh tham chiếu', 'Ảnh chờ duyệt', 'Videos']) fs.mkdirSync(path.join(dir, d));
    const main = byId(dir, 'CHAR-EZRA');
    assert.deepEqual(main.variants, ['CHAR-EZRA-C02', 'CHAR-EZRA-C03']); assert.equal(main.base, null);
    assert.equal(byId(dir, 'CHAR-EZRA-C02').base, 'CHAR-EZRA');
    assert.equal(byId(dir, 'CHAR-JALEN').base, null); assert.deepEqual(byId(dir, 'CHAR-JALEN').variants, []);
    assert.equal(main.note, 'Vai trò: Nam chính', '"Thông tin nhân vật" is read as the note');
    assert.equal(byId(dir, 'CHAR-EZRA-C02').name, 'Ezra, the finance man, a Black man in his thirties');
    assert.equal(byId(dir, 'PROP-HAT').name, 'his hat');
    assert.equal(byId(dir, 'LOC-BANK').name, '', 'generic "the place" is not a name');
    assert.throws(() => refs.setFace(dir, 'CHAR-EZRA-C03', { name: 'f.png', base64: pixel.toString('base64') }), /chỉ ảnh chính CHAR-EZRA/);
    const approved = image(path.join(dir, 'Ảnh tham chiếu', 'CHAR-EZRA.png'), 'ezra', 50);
    // The sheet's outfit prompt already says "same person": no second note is added.
    let job = projectJobs.prepare('/generate-image-pro', { prompt: main.variants && byId(dir, 'CHAR-EZRA-C02').prompt, project: { root: dir, kind: 'reference', id: 'CHAR-EZRA-C02' } });
    assert.deepEqual(job.data.referencePaths, [approved]); assert.doesNotMatch(job.data.prompt, /IMPORTANT/);
    job = projectJobs.prepare('/generate-image-pro', { prompt: 'Ezra in a suit', project: { root: dir, kind: 'reference', id: 'CHAR-EZRA-C03' } });
    assert.deepEqual(job.data.referencePaths, [approved]); assert.match(job.data.prompt, /IMPORTANT: .*same person/);
});
