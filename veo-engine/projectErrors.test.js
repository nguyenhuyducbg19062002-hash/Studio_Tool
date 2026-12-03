const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const { Module } = require('module');
const XLSX = require('xlsx');
const errors = require('./projectErrors');
const scenes = require('./projectScenes');
const refs = require('./projectReferences');
const claude = require('./claudeAnalyzer');

const PREFIX = 'vidora-errors-';
const pixel = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aifoAAAAASUVORK5CYII=', 'base64');
function tempDir() { return fs.mkdtempSync(path.join(os.tmpdir(), PREFIX)); }
function removeTemp(dir) { const target = path.resolve(dir); assert.ok(target.startsWith(path.resolve(os.tmpdir()) + path.sep) && path.basename(target).startsWith(PREFIX)); fs.rmSync(target, { recursive: true, force: true }); }
function sheet(file, name, rows) { const book = XLSX.utils.book_new(); XLSX.utils.book_append_sheet(book, XLSX.utils.aoa_to_sheet(rows), name); require('./fileRetry').retry(() => fs.writeFileSync(file, XLSX.write(book, { type: 'buffer', bookType: 'xlsx' }))); }
function write(file, content, ageSeconds = 0) { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, content); const t = new Date(Date.now() - ageSeconds * 1000); fs.utimesSync(file, t, t); return file; }
const celebrity = () => Object.assign(new Error('Google Flow báo video vi phạm. [PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED]'), { code: 'FLOW_VIDEO_POLICY_REJECTED' });
// 001 done with A + B + LOC-1. 002 (A, C) and 003 (A, C, D) fail as celebrity. 004 (B, PROP-1) fails as unsafe.
// 005 (A, B) fails as celebrity although both images passed before -> unexplained.
function project(dir) {
    sheet(path.join(dir, 'all-video-prompts.xlsx'), 'video-prompts', [
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)', 'Tóm tắt segment (tiếng Việt)'],
        [1, 'Scene one @CHAR-A-1', 'CHAR-A-1; CHAR-B-1; LOC-1', 8, 'Một'], [2, 'Scene two', 'CHAR-A-1; CHAR-C-1', 8, 'Hai'],
        [3, 'Scene three', 'CHAR-A-1; CHAR-C-1; CHAR-D-1', 8, 'Ba'], [4, 'Scene four', 'CHAR-B-1; PROP-1', 8, 'Bốn'], [5, 'Scene five', 'CHAR-A-1; CHAR-B-1', 8, 'Năm']
    ]);
    sheet(path.join(dir, 'reference-prompts.xlsx'), 'reference-prompts', [['Reference ID', 'Prompt tạo reference', 'Chú thích'], ['CHAR-A-1', 'A', 'Anna'], ['CHAR-B-1', 'B', 'Ben'], ['CHAR-C-1', 'C', 'Cara'], ['CHAR-D-1', 'D', 'Dan'], ['LOC-1', 'Room', ''], ['PROP-1', 'Cup', '']]);
    for (const id of ['CHAR-A-1', 'CHAR-B-1', 'CHAR-C-1', 'CHAR-D-1', 'LOC-1', 'PROP-1']) write(path.join(dir, 'Ảnh tham chiếu', `${id}.png`), Buffer.concat([pixel, Buffer.from(id)]), 3600);
    fs.mkdirSync(path.join(dir, 'Ảnh chờ duyệt'));
    write(path.join(dir, 'Videos', '001.mp4'), 'v');
    scenes.markFailed(dir, '002', 'acc', celebrity());
    scenes.markFailed(dir, '003', 'acc', celebrity());
    scenes.markFailed(dir, '004', 'acc', Object.assign(new Error('[PUBLIC_ERROR_UNSAFE_GENERATION]'), { code: 'FLOW_VIDEO_POLICY_REJECTED' }));
    scenes.markFailed(dir, '005', 'acc', celebrity());
    return dir;
}

test('suspects: images that never passed, ranked by failed scenes; unexplained failures point at prompt or combination', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    const r = errors.analyze(dir);
    assert.deepEqual(r.suspects.map(s => [s.id, s.type, s.scenes]), [['CHAR-C-1', 'celebrity', ['002', '003']], ['CHAR-D-1', 'celebrity', ['003']], ['PROP-1', 'other', ['004']]]);
    assert.deepEqual(r.unexplained.map(u => [u.key, u.verdict]), [['005', 'prompt_or_combination']]);
    assert.equal(errors.failureType({ publicCode: 'PUBLIC_ERROR_IP_INPUT_IMAGE' }), 'input');
});

test('automatic flags: celebrity suspects are flagged without moving the image; a replaced image is no longer blamed', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    let r = errors.autoFlag(dir);
    assert.deepEqual(r.flagged.sort(), ['CHAR-C-1', 'CHAR-D-1'], 'unsafe-content suspects are listed but not flagged');
    const c = refs.list(dir).references.find(x => x.id === 'CHAR-C-1');
    assert.equal(c.flag.source, 'auto'); assert.equal(c.flag.type, 'celebrity'); assert.deepEqual(c.flag.scenes, ['002', '003']);
    assert.ok(fs.existsSync(path.join(dir, 'Ảnh tham chiếu', 'CHAR-C-1.png')));
    assert.deepEqual(errors.autoFlag(dir).flagged, [], 'nothing new on a second run');
    // A manual flag is never cleared automatically.
    refs.flag(dir, 'CHAR-B-1', { type: 'other', note: 'tay' });
    // New image for C approved -> C leaves the suspect list (its failures predate the new image).
    write(path.join(dir, 'Ảnh chờ duyệt', 'CHAR-C-1.png'), 'new');
    refs.approve(dir, path.join(dir, 'Ảnh chờ duyệt', 'CHAR-C-1.png'));
    assert.equal(fs.readdirSync(path.join(dir, 'Ảnh tham chiếu', '_loi')).length, 1);
    r = errors.autoFlag(dir);
    assert.ok(!r.suspects.some(s => s.id === 'CHAR-C-1'));
    assert.equal(refs.list(dir).references.find(x => x.id === 'CHAR-C-1').flag, null);
    // D passes in a later scene -> its automatic flag is cleared.
    write(path.join(dir, 'Videos', '003.mp4'), 'v');
    r = errors.autoFlag(dir);
    assert.deepEqual(r.cleared, ['CHAR-D-1']);
    assert.equal(refs.list(dir).references.find(x => x.id === 'CHAR-B-1').flag.source, 'manual');
});

test('request records keep what was sent and catch app-side mistakes', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    const scene = scenes.list(dir).scenes.find(s => s.key === '001');
    const sentFile = path.join(dir, 'Ảnh tham chiếu', 'CHAR-A-1.png');
    const req = errors.startRequest(dir, scene, { prompt: 'Scene one @CHAR-A-1 @LOC-9', referencePaths: [sentFile, sentFile], videoModel: 'veo_3_lite', videoDuration: 8, aspectRatio: '16:9', mode: 'image-to-video' }, 'acc');
    req.hooks.upload(sentFile, null);
    req.hooks.upload(sentFile, Object.assign(new Error('[PUBLIC_ERROR_IP_INPUT_IMAGE]'), { code: 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED' }));
    req.finish({ ok: false, error: errors.errorInfo(new Error('x')) });
    const [record] = errors.listRequests(dir, '001');
    assert.equal(record.prompt, 'Scene one @CHAR-A-1 @LOC-9');
    assert.equal(record.stage, 'upload');
    assert.deepEqual(record.uploads.map(u => [u.id, u.ok]), [['CHAR-A-1', true], ['CHAR-A-1', false]]);
    assert.equal(record.uploads[1].error.publicCode, 'PUBLIC_ERROR_IP_INPUT_IMAGE');
    assert.deepEqual(record.appChecks.map(c => c.code).sort(), ['DUPLICATE_IMAGE', 'PROMPT_ID_NOT_SENT', 'REFERENCE_NOT_SENT', 'REFERENCE_NOT_SENT'].sort());
    assert.ok(!JSON.stringify(record).includes('SID='), 'no cookie in records');
});

test('probes: a blocked single-image video confirms the image, a passing one clears an automatic flag', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    errors.autoFlag(dir);
    const plan = errors.probePlan(dir, ['CHAR-C-1', 'CHAR-D-1', 'CHAR-Z-1']);
    assert.deepEqual(plan.jobs.map(j => [j.key, j.data.videoModel, j.data.videoDuration, j.data.referencePaths.length]), [['CHAR-C-1', 'omi-1.2', 4, 1], ['CHAR-D-1', 'omi-1.2', 4, 1]]);
    assert.equal(plan.skipped[0].id, 'CHAR-Z-1');
    errors.recordProbe(dir, 'CHAR-C-1', path.join(dir, 'Ảnh tham chiếu', 'CHAR-C-1.png'), celebrity());
    errors.recordProbe(dir, 'CHAR-D-1', path.join(dir, 'Ảnh tham chiếu', 'CHAR-D-1.png'), null);
    const list = refs.list(dir).references;
    assert.equal(list.find(x => x.id === 'CHAR-C-1').flag.source, 'probe');
    assert.equal(list.find(x => x.id === 'CHAR-D-1').flag, null);
    assert.deepEqual(Object.fromEntries(Object.entries(errors.readProbes(dir)).map(([k, v]) => [k, v.map(e => e.outcome)])), { 'CHAR-C-1': ['blocked'], 'CHAR-D-1': ['passed'] });
    // Automatic analysis keeps the probe-confirmed flag.
    errors.autoFlag(dir);
    assert.equal(refs.list(dir).references.find(x => x.id === 'CHAR-C-1').flag.source, 'probe');
});

test('Claude analysis: settings, availability, the question it gets and the stored answer', async t => {
    const dir = project(tempDir()); const data = tempDir();
    t.after(() => { claude._setTransport(null); claude._setSettingsFile(path.join(__dirname, 'data', 'claude-settings.json')); removeTemp(dir); removeTemp(data); });
    claude._setSettingsFile(path.join(data, 'claude-settings.json'));
    claude._setTransport({ status: async () => ({ available: false }) });
    let st = await claude.status();
    assert.equal(st.active, null);
    await assert.rejects(claude.analyze(dir, { type: 'scene', key: '002' }), /Chưa kết nối được Claude/);
    assert.throws(() => claude.saveSettings({ apiKey: 'abc' }), /sk-ant-/);
    claude.saveSettings({ apiKey: 'sk-ant-api03-' + 'x'.repeat(40) });
    st = await claude.status();
    assert.equal(st.active, 'api'); assert.equal(st.model, 'claude-opus-5-5'); assert.ok(!st.api.key.includes('x'.repeat(20)), 'key is masked');
    let seen;
    claude._setTransport({ status: async () => ({ available: true, path: 'claude', version: '2.x' }), call: async (mode, ctx) => { seen = { mode, ...ctx, files: ctx.images.map(i => fs.existsSync(i.path)) }; return { model: 'fake', result: { cause: 'reference_image', confidence: 'high', summary: 'Ảnh CHAR-C-1 giống người nổi tiếng', suspects: [{ id: 'CHAR-C-1', reason: 'mặt' }], fix: { type: 'reference_prompt', referencePrompts: [{ id: 'CHAR-C-1', prompt: 'C, ordinary face', change: 'đổi mặt' }], videoPrompts: [], appIssue: '' }, evidence: ['002', '003'] } }; } });
    st = await claude.status();
    assert.equal(st.active, 'cli', 'Claude on this machine wins in auto mode');
    const out = await claude.analyze(dir, { type: 'reference', id: 'CHAR-C-1' });
    assert.equal(seen.mode, 'cli');
    assert.deepEqual(seen.data.failedScenes.map(s => s.key), ['002', '003']);
    assert.deepEqual(seen.data.successfulScenes.map(s => s.key), ['001'], 'scenes sharing characters are compared');
    assert.ok(seen.images.some(i => /CHAR-C-1/.test(i.label)) && seen.files.every(Boolean));
    assert.match(seen.prompt, /PROMINENT_PEOPLE/); assert.match(seen.prompt, /tiếng Việt/);
    assert.equal(out.result.fix.referencePrompts[0].prompt, 'C, ordinary face');
    assert.ok(!fs.existsSync(path.join(dir, '.vidora', 'analysis', 'work')) || !fs.readdirSync(path.join(dir, '.vidora', 'analysis', 'work')).length, 'work copies removed');
    const stored = claude.listAnalyses(dir);
    assert.equal(stored.length, 1); assert.deepEqual(stored[0].target.scenes, ['002', '003']);
    assert.equal(errors.report(dir, '002').analyses.length, 1);
    await assert.rejects(claude.analyze(dir, { type: 'scene', key: '001' }), /Chưa có cảnh lỗi/);
    assert.deepEqual(claude.extractJson('```json\n{"a":1}\n```'), { a: 1 });
    claude.saveSettings({ mode: 'api' });
    assert.equal((await claude.status()).active, 'api');
});

test('an upload rejected for one exact image flags that image for certain (through the real backend)', async t => {
    const root = tempDir();
    const dir = path.join(root, 'P'); fs.mkdirSync(dir);
    sheet(path.join(dir, 'all-video-prompts.xlsx'), 'video-prompts', [['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)'], [1, 'Scene one', 'CHAR-A-1; CHAR-B-1', 8]]);
    sheet(path.join(dir, 'reference-prompts.xlsx'), 'reference-prompts', [['Reference ID', 'Prompt tạo reference'], ['CHAR-A-1', 'A'], ['CHAR-B-1', 'B']]);
    for (const id of ['CHAR-A-1', 'CHAR-B-1']) write(path.join(dir, 'Ảnh tham chiếu', `${id}.png`), Buffer.concat([pixel, Buffer.from(id)]));
    fs.mkdirSync(path.join(dir, 'Videos'));
    process.env.NODE_PATH = path.join(__dirname, 'node_modules'); Module._initPaths(); delete process.env.FLOW_API_MODE;
    const app = path.join(root, 'app'); fs.mkdirSync(app);
    for (const name of fs.readdirSync(__dirname)) if (/\.js$/.test(name) && !name.endsWith('.test.js')) fs.copyFileSync(path.join(__dirname, name), path.join(app, name));
    fs.cpSync(path.join(__dirname, 'public'), path.join(app, 'public'), { recursive: true });
    const utils = require(path.join(app, 'utils'));
    utils.saveAccounts({ ultra_a: { name: 'ultra_a', type: 'ultra', credits: 100, status: 'ready', cookie: 'SID=fixture' } }, true);
    const bBytes = Buffer.concat([pixel, Buffer.from('CHAR-B-1')]).toString('base64');
    const logic = require(path.join(app, 'logic'));
    logic.uploadImageBananaProLogic = async b64 => { if (b64.includes(bBytes.slice(-12))) throw Object.assign(new Error('Upload bị từ chối [PUBLIC_ERROR_IP_INPUT_IMAGE]'), { code: 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED', permanent: true }); return 'media'; };
    logic.generateVideoLogic = async () => { throw new Error('should not be reached'); };
    const { app: server } = require(path.join(app, 'server'));
    const listener = server.listen(0, '127.0.0.1'); await new Promise(r => listener.once('listening', r));
    t.after(async () => { listener.closeAllConnections(); await new Promise(r => listener.close(r)); removeTemp(root); });
    const base = `http://127.0.0.1:${listener.address().port}`;
    const request = async (route, body) => { const r = await fetch(base + route, { method: body ? 'POST' : 'GET', headers: { 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined }); return r.json(); };
    const plan = await request('/api/project/scenes/plan', { root: dir, model: 'omi-1.2' });
    const job = await request('/api/generation-jobs', { endpoint: '/generate-video', acc: 'ultra_a', data: { aspectRatio: '16:9', resolution: '720p', ...plan.jobs[0].data } });
    let p; for (let i = 0; i < 200; i++) { p = await request(`/api/generation-jobs/${job.jobId}`); if (p.status === 'done') break; await new Promise(r => setTimeout(r, 30)); }
    assert.equal(p.result.success, false);
    const records = (await request('/api/project/requests', { root: dir, key: '001' })).requests;
    assert.equal(records.length, 1); assert.equal(records[0].stage, 'upload');
    assert.deepEqual(records[0].uploads.map(u => [u.id, u.ok]), [['CHAR-A-1', true], ['CHAR-B-1', false]]);
    const list = (await request('/api/project/references', { root: dir })).references;
    const b = list.find(r => r.id === 'CHAR-B-1');
    assert.equal(b.flag.type, 'input'); assert.match(b.flag.note, /đúng ảnh này/);
    assert.equal(list.find(r => r.id === 'CHAR-A-1').flag, null, 'the image that uploaded fine is not blamed');
    const reportOut = (await request('/api/project/report', { root: dir, key: '001' })).report;
    assert.equal(reportOut.scenes[0].requests.length, 1);
});
