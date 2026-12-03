const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const { Module } = require('module');
const XLSX = require('xlsx');
const scenes = require('./projectScenes');
const refs = require('./projectReferences');

const PREFIX = 'vidora-scenes-';
const pixel = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aifoAAAAASUVORK5CYII=', 'base64');
function tempDir() { return fs.mkdtempSync(path.join(os.tmpdir(), PREFIX)); }
function removeTemp(dir) { const target = path.resolve(dir); assert.ok(target.startsWith(path.resolve(os.tmpdir()) + path.sep) && path.basename(target).startsWith(PREFIX)); fs.rmSync(target, { recursive: true, force: true }); }
function sheet(file, name, rows) { const book = XLSX.utils.book_new(); XLSX.utils.book_append_sheet(book, XLSX.utils.aoa_to_sheet(rows), name); require('./fileRetry').retry(() => fs.writeFileSync(file, XLSX.write(book, { type: 'buffer', bookType: 'xlsx' }))); }
function write(file, content, ageSeconds = 0) { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, content); const t = new Date(Date.now() - ageSeconds * 1000); fs.utimesSync(file, t, t); return file; }
// 001 done (two files), 002 waits for LOC-2, 003 failed earlier, 004 ready, 005 has 4 images.
function project(dir) {
    sheet(path.join(dir, 'all-video-prompts.xlsx'), 'video-prompts', [
        ['STT segment', 'Nội dung prompt của segment', 'Reference IDs', 'Thời lượng (giây)', 'Tóm tắt segment (tiếng Việt)'],
        [1, 'Scene one', 'CHAR-A-1; LOC-1', 15, 'Một'], [2, 'Scene two', 'CHAR-A-1; LOC-2', 9, 'Hai'],
        [3, 'Scene three', 'CHAR-X-1', 13, 'Ba'], [4, 'Scene four', 'CHAR-A-1', 8, 'Bốn'],
        [5, 'Scene five', 'CHAR-A-1; CHAR-X-1; LOC-1; PROP-1', 6, 'Năm']
    ]);
    sheet(path.join(dir, 'reference-prompts.xlsx'), 'reference-prompts', [['Reference ID', 'Prompt tạo reference'], ['CHAR-A-1', 'A'], ['CHAR-X-1', 'X'], ['LOC-1', 'Room'], ['LOC-2', 'Hall'], ['PROP-1', 'Cup']]);
    for (const id of ['CHAR-A-1', 'CHAR-X-1', 'LOC-1', 'PROP-1']) write(path.join(dir, 'Ảnh tham chiếu', `${id}.png`), Buffer.concat([pixel, Buffer.from(id)]), 3600);
    fs.mkdirSync(path.join(dir, 'Ảnh chờ duyệt'));
    write(path.join(dir, 'Videos', '001.mp4'), 'v1'); write(path.join(dir, 'Videos', '001_(1).mp4'), 'v1b');
    write(path.join(dir, 'Videos', '009.mp4'), ''); // empty file = not a finished video
    return dir;
}
const status = (dir, model) => Object.fromEntries(scenes.list(dir, { model }).scenes.map(s => [s.key, s.status]));

test('video file names map back to their scene', () => {
    assert.deepEqual(['001.mp4', '001_(1).mp4', '001_2.mp4', '012_2_(3).mp4', 'E01-31.mp4'].map(scenes.videoKey), ['001', '001', '001', '012', 'E01-31']);
});

test('scene status comes from Videos/, reference images and the run journal', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    scenes.markRunning(dir, '003', 'acc'); scenes.markFailed(dir, '003', 'acc', Object.assign(new Error('Google: [PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED]'), { code: 'FLOW_VIDEO_POLICY_REJECTED' }));
    assert.deepEqual(status(dir), { '001': 'done', '002': 'missing', '003': 'error', '004': 'ready', '005': 'ready' });
    const list = scenes.list(dir, { model: 'veo_3_lite' });
    const s1 = list.scenes[0], s2 = list.scenes[1], s3 = list.scenes[2], s5 = list.scenes[4];
    assert.deepEqual(s1.videos.map(v => v.name), ['001.mp4', '001_(1).mp4']);
    assert.deepEqual(s2.missingRefs, ['LOC-2']);
    assert.equal(s3.lastAttempt.publicCode, 'PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED');
    assert.equal(s3.lastAttempt.status, 'error');
    assert.deepEqual(s5.tooManyImages, { count: 4, max: 3 }, 'Veo takes 3 images');
    assert.equal(scenes.list(dir, { model: 'omi-1.2' }).scenes[4].tooManyImages, null);
    assert.deepEqual(list.counts, { total: 5, done: 1, ready: 2, missing: 1, review: 0, error: 1, running: 0 });
    assert.equal(s1.summary, 'Một');
});

test('stopped or account-level attempts are not scene errors; a fixed error becomes ready again', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    scenes.markFailed(dir, '004', 'acc', new Error('STOPPED_BY_USER'));
    scenes.markFailed(dir, '005', 'acc', Object.assign(new Error('Token hết hạn hoặc không hợp lệ (401)'), { code: 401 }));
    assert.equal(status(dir)['004'], 'ready'); assert.equal(status(dir)['005'], 'ready');
    assert.equal(scenes.readRuns(dir).scenes['004'].attempts[0].status, 'interrupted');
    // Error, then the suspect image is replaced through the pending folder -> ready again.
    scenes.markFailed(dir, '003', 'acc', Object.assign(new Error('[PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED]'), { code: 'FLOW_VIDEO_POLICY_REJECTED' }));
    assert.equal(status(dir)['003'], 'error');
    refs.flag(dir, 'CHAR-X-1', { type: 'celebrity', scenes: ['003'] });
    write(path.join(dir, 'Ảnh chờ duyệt', 'CHAR-X-1.png'), 'new face');
    refs.approve(dir, path.join(dir, 'Ảnh chờ duyệt', 'CHAR-X-1.png'));
    const s3 = scenes.list(dir).scenes[2];
    assert.equal(s3.status, 'ready'); assert.equal(s3.fixedAfterError, true);
    // Error, then the scene prompt is edited -> ready again; the edit is what gets sent.
    scenes.markFailed(dir, '004', 'acc', Object.assign(new Error('[PUBLIC_ERROR_UNSAFE_GENERATION]'), { code: 'FLOW_VIDEO_POLICY_REJECTED' }));
    assert.equal(status(dir)['004'], 'error');
    scenes.savePrompt(dir, '4', 'Scene four, calmer');
    assert.equal(status(dir)['004'], 'ready');
    assert.equal(scenes.plan(dir, { mode: 'pending' }).jobs.find(j => j.key === '004').data.prompt, 'Scene four, calmer');
});

test('plan: Chạy sends only ready scenes; re-runs are explicit', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    scenes.markFailed(dir, '003', 'acc', Object.assign(new Error('[PUBLIC_ERROR_UNSAFE_GENERATION]'), { code: 'FLOW_VIDEO_POLICY_REJECTED' }));
    let p = scenes.plan(dir, { mode: 'pending', model: 'omi-1.2' });
    assert.deepEqual(p.jobs.map(j => j.key), ['004', '005']);
    const j5 = p.jobs[1].data;
    assert.equal(j5.videoModel, 'omi-1.2'); assert.equal(j5.videoDuration, 6); assert.equal(j5.mode, 'image-to-video');
    assert.deepEqual(j5.referencePaths.map(f => path.basename(f)), ['CHAR-A-1.png', 'CHAR-X-1.png', 'LOC-1.png', 'PROP-1.png'], 'binding order kept');
    assert.deepEqual(j5.project, { root: path.resolve(dir), kind: 'scene', id: '005', force: false });
    p = scenes.plan(dir, { mode: 'pending', model: 'veo_3_lite' });
    assert.deepEqual(p.jobs.map(j => j.key), ['004']);
    assert.match(p.skipped.find(s => s.key === '005').reason, /model chỉ nhận 3/);
    p = scenes.plan(dir, { mode: 'errors', model: 'omi-1.2' });
    assert.deepEqual(p.jobs.map(j => j.key), ['003']); assert.equal(p.jobs[0].data.videoDuration, 15, '13s rounds up to 15s');
    assert.equal(p.jobs[0].data.project.force, true);
    p = scenes.plan(dir, { mode: 'selected', keys: ['1', '002'], model: 'omi-1.2' });
    assert.deepEqual(p.jobs.map(j => j.key), ['001'], 'a done scene can be re-run on request');
    assert.match(p.skipped[0].reason, /Thiếu ảnh: LOC-2/);
    assert.throws(() => scenes.plan(dir, { mode: 'all' }), /không hợp lệ/);
    // "▶ Chạy" on one scene: only that scene, never the whole list of ready scenes.
    assert.deepEqual(scenes.plan(dir, { mode: 'pending', keys: ['005'], model: 'omi-1.2' }).jobs.map(j => j.key), ['005']);
    assert.deepEqual(scenes.plan(dir, { mode: 'chosen', keys: ['4'], model: 'omi-1.2' }).jobs.map(j => j.key), ['004']);
});

test('Ghi vào Excel writes edited prompts back after a backup', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    assert.deepEqual(scenes.writeBack(dir), { written: 0 });
    scenes.savePrompt(dir, '002', 'Scene two edited');
    const out = scenes.writeBack(dir);
    assert.equal(out.written, 1); assert.ok(fs.existsSync(out.backup));
    const rows = XLSX.utils.sheet_to_json(XLSX.readFile(path.join(dir, 'all-video-prompts.xlsx')).Sheets['video-prompts'], { header: 1 });
    assert.equal(rows[2][1], 'Scene two edited'); assert.equal(rows[1][1], 'Scene one');
    const backupRows = XLSX.utils.sheet_to_json(XLSX.readFile(out.backup).Sheets['video-prompts'], { header: 1 });
    assert.equal(backupRows[2][1], 'Scene two');
});

test('project run through the real backend: saves into Videos/, journals each scene, resumes without redoing and records content errors', async t => {
    const root = tempDir();
    const dir = path.join(root, 'IDEA'); fs.mkdirSync(dir); project(dir);
    process.env.NODE_PATH = path.join(__dirname, 'node_modules'); Module._initPaths(); delete process.env.FLOW_API_MODE;
    const app = path.join(root, 'app'); fs.mkdirSync(app);
    for (const name of fs.readdirSync(__dirname)) if (/\.js$/.test(name) && !name.endsWith('.test.js')) fs.copyFileSync(path.join(__dirname, name), path.join(app, name));
    fs.cpSync(path.join(__dirname, 'public'), path.join(app, 'public'), { recursive: true });
    const utils = require(path.join(app, 'utils'));
    utils.saveAccounts({ ultra_a: { name: 'ultra_a', type: 'ultra', credits: 100, status: 'ready', cookie: 'SID=fixture' } }, true);
    utils.saveSettings({ save_path: path.join(root, 'elsewhere'), download_mode: 'manual' });
    const logic = require(path.join(app, 'logic')), calls = [];
    logic.uploadImageBananaProLogic = async b64 => `media-${b64.length}`;
    logic.generateVideoLogic = async (...args) => {
        calls.push({ prompt: args[0], duration: args[14] });
        if (/three/.test(args[0])) throw Object.assign(new Error('Google Flow báo video vi phạm. [PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED]'), { code: 'FLOW_VIDEO_POLICY_REJECTED', permanent: true });
        return { success: true, media: [{ url: `data:video/mp4;base64,${Buffer.from(args[0]).toString('base64')}`, type: 'video' }] };
    };
    const { app: server } = require(path.join(app, 'server'));
    const listener = server.listen(0, '127.0.0.1'); await new Promise(r => listener.once('listening', r));
    t.after(async () => { listener.closeAllConnections(); await new Promise(r => listener.close(r)); require(path.join(app, 'projectScenes')).unwatchAll(); removeTemp(root); });
    const base = `http://127.0.0.1:${listener.address().port}`;
    const request = async (route, body) => { const r = await fetch(base + route, { method: body ? 'POST' : 'GET', headers: { 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined }); return { status: r.status, data: await r.json() }; };
    const run = async (jobs) => {
        const results = {};
        for (const job of jobs) {
            const r = await request('/api/generation-jobs', { endpoint: '/generate-video', acc: 'ultra_a', data: { aspectRatio: '16:9', resolution: '720p', ...job.data } });
            assert.equal(r.status, 202, JSON.stringify(r.data));
            let p; for (let i = 0; i < 200; i++) { p = await request(`/api/generation-jobs/${r.data.jobId}`); if (p.data.status === 'done') break; await new Promise(res => setTimeout(res, 30)); }
            results[job.key] = p.data.result;
        }
        return results;
    };
    let plan = (await request('/api/project/scenes/plan', { root: dir, model: 'omi-1.2', mode: 'pending' })).data;
    assert.deepEqual(plan.jobs.map(j => j.key), ['003', '004', '005']);
    let results = await run(plan.jobs);
    assert.equal(results['004'].success, true);
    assert.deepEqual(results['004'].project.saved, [path.join(dir, 'Videos', '004.mp4')]);
    assert.equal(fs.readFileSync(path.join(dir, 'Videos', '004.mp4'), 'utf8'), 'Scene four');
    assert.ok(!fs.existsSync(path.join(root, 'elsewhere')), 'project videos ignore the global save folder');
    assert.equal(results['003'].success, false);
    let list = (await request('/api/project/scenes', { root: dir })).data;
    const by = Object.fromEntries(list.scenes.map(s => [s.key, s]));
    assert.equal(by['004'].status, 'done'); assert.equal(by['005'].status, 'done');
    assert.equal(by['003'].status, 'error'); assert.equal(by['003'].lastAttempt.publicCode, 'PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED');
    assert.deepEqual(scenes.readRuns(dir).scenes['004'].attempts.map(a => a.status), ['running', 'done']);
    // Closing and reopening the app = planning again: nothing left to run, nothing redone.
    plan = (await request('/api/project/scenes/plan', { root: dir, model: 'omi-1.2', mode: 'pending' })).data;
    assert.deepEqual(plan.jobs, []);
    // A stale "Chạy" payload for a finished scene is refused by the backend.
    const stale = await run([{ key: '004', data: { prompt: 'Scene four', mode: 'image-to-video', videoModel: 'omi-1.2', videoDuration: 8, referencePaths: [path.join(dir, 'Ảnh tham chiếu', 'CHAR-A-1.png')], project: { root: dir, kind: 'scene', id: '004', force: false } } }]);
    assert.match(stale['004'].error, /SCENE_DONE/);
    // Explicit re-run of a done scene adds a numbered file, never overwrites.
    plan = (await request('/api/project/scenes/plan', { root: dir, model: 'omi-1.2', mode: 'selected', keys: ['004'] })).data;
    results = await run(plan.jobs);
    assert.deepEqual(results['004'].project.saved, [path.join(dir, 'Videos', '004_(1).mp4')]);
    assert.equal(fs.readFileSync(path.join(dir, 'Videos', '004.mp4'), 'utf8'), 'Scene four');
    const calledBefore = calls.length;
    plan = (await request('/api/project/scenes/plan', { root: dir, model: 'omi-1.2', mode: 'errors' })).data;
    assert.deepEqual(plan.jobs.map(j => j.key), ['003']);
    assert.equal(calls.length, calledBefore);
    const watched = await request('/api/project/watch', { root: dir });
    assert.ok(watched.data.version >= 1);
});

test('live progress of a running scene and the typical run time', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    scenes.markRunning(dir, '004', 'acc');
    let p = scenes.list(dir).scenes.find(s => s.key === '004').progress;
    assert.equal(p.stage, 'start'); assert.equal(p.account, 'acc');
    scenes.progress(dir, '004', 'upload', { done: 0, total: 1 });
    assert.deepEqual([scenes.list(dir).scenes.find(s => s.key === '004').progress.stage, scenes.list(dir).scenes.find(s => s.key === '004').progress.uploadTotal], ['upload', 1]);
    scenes.progress(dir, '004', 'video-submit');
    scenes.progress(dir, '004', 'attempt-error', { category: 'busy' });
    scenes.progress(dir, '004', 'video-submit-accepted');
    scenes.progress(dir, '004', 'render-poll', { polls: 3 });
    p = scenes.list(dir).scenes.find(s => s.key === '004').progress;
    assert.equal(p.stage, 'render'); assert.equal(p.polls, 3); assert.equal(p.retries, 1); assert.equal(p.lastError, 'busy'); assert.ok(p.renderAt && p.beat >= p.startedAt);
    scenes.progress(dir, '999', 'render-poll', {}); // not running: ignored
    scenes.markDone(dir, '004', 'acc', ['004.mp4']);
    assert.equal(scenes.list(dir).scenes.find(s => s.key === '004').progress, null);
    assert.deepEqual(scenes.typicalSeconds({ scenes: { a: { attempts: [{ status: 'running', at: '2026-01-01T00:00:00Z' }, { status: 'done', at: '2026-01-01T00:02:00Z' }] }, b: { attempts: [{ status: 'running', at: '2026-01-01T00:00:00Z' }, { status: 'error', at: '2026-01-01T00:00:30Z' }, { status: 'running', at: '2026-01-01T01:00:00Z' }, { status: 'done', at: '2026-01-01T01:01:30Z' }] } } }), 120);
    assert.equal(scenes.typicalSeconds({ scenes: {} }), null);
});

test('a scene whose reference has a new image waiting for approval is held', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    write(path.join(dir, 'Ảnh chờ duyệt', 'CHAR-A-1.png'), Buffer.concat([pixel, Buffer.from('remade')]));
    const by = Object.fromEntries(scenes.list(dir, { model: 'omi-1.2' }).scenes.map(s => [s.key, s]));
    assert.equal(by['004'].status, 'review'); assert.deepEqual(by['004'].reviewRefs, ['CHAR-A-1']);
    assert.equal(by['001'].status, 'done', 'a finished scene stays done');
    const plan = scenes.plan(dir, { mode: 'selected', keys: ['004'], model: 'omi-1.2' });
    assert.deepEqual(plan.jobs, []); assert.match(plan.skipped[0].reason, /Chờ duyệt ảnh mới: CHAR-A-1/);
});

test('analysis book: every analysis with its suggestions as to-dos that follow the project', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    const book = require('./analysisBook');
    const created = new Date(Date.now() - 60000).toISOString();
    fs.mkdirSync(path.join(dir, '.vidora', 'analysis'), { recursive: true });
    fs.writeFileSync(path.join(dir, '.vidora', 'analysis', '20260101-000000__project.json'), JSON.stringify({ target: { type: 'project', scenes: ['003', '004'] }, mode: 'cli', createdAt: created,
        result: { cause: 'reference_image', confidence: 'high', summary: 'X', suspects: [], evidence: [], fix: { referencePrompts: [{ id: 'CHAR-X-1', change: 'c1', prompt: 'p1' }, { id: 'LOC-1', change: 'c2', prompt: 'p2' }], videoPrompts: [{ key: '004', change: 'c3', prompt: 'p3' }] } } }));
    let b = book.book(dir);
    assert.equal(b.open, 3);
    assert.deepEqual(b.analyses[0].items.map(i => i.key + '=' + i.state), ['ref:CHAR-X-1=todo', 'ref:LOC-1=todo', 'scene:004=todo']);
    refs.savePrompt(dir, 'CHAR-X-1', 'p1');
    scenes.savePrompt(dir, '004', 'p3');
    write(path.join(dir, 'Ảnh chờ duyệt', 'LOC-1.png'), Buffer.concat([pixel, Buffer.from('loc')]));
    b = book.book(dir);
    assert.deepEqual(b.analyses[0].items.map(i => i.state), ['edited', 'review', 'edited']);
    refs.approve(dir, path.join(dir, 'Ảnh chờ duyệt', 'LOC-1.png'), { confirm: true });
    book.mark(dir, '20260101-000000__project.json', 'scene:004', 'skipped');
    b = book.book(dir);
    assert.deepEqual(b.analyses[0].items.map(i => i.state), ['edited', 'done', 'skipped']);
    assert.equal(b.open, 1);
    book.mark(dir, '20260101-000000__project.json', 'scene:004', 'todo');
    assert.equal(book.book(dir).analyses[0].items[2].state, 'edited');
    assert.throws(() => book.mark(dir, '../x.json', 'scene:004', 'done'));
    book.archive(dir, '20260101-000000__project.json');
    assert.equal(book.book(dir).analyses.length, 0);
    assert.ok(fs.existsSync(path.join(dir, '.vidora', 'analysis', '_bo', '20260101-000000__project.json')));
});

test('a video in "phim" also counts: the scene is done even when videos are saved to Videos', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    write(path.join(dir, 'phim', '004.mp4'), 'v4');
    const s = status(dir);
    assert.equal(s['004'], 'done');
    assert.equal(s['001'], 'done', 'Videos still counts');
    assert.equal(scenes.list(dir).videosDir, path.join(dir, 'Videos'), 'new videos still go to the chosen folder');
});

test('plan "chosen" (Chạy cảnh đã chọn): runs the ticked scenes, skips the ones that already have a video', t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    write(path.join(dir, 'phim', '004.mp4'), 'v4');
    const p = scenes.plan(dir, { mode: 'chosen', keys: ['001', '004', '005'] });
    assert.deepEqual(p.jobs.map(j => j.key), ['005']);
    assert.equal(p.jobs[0].data.project.force, false, 'the job itself also refuses to make a second video');
    assert.deepEqual(p.skipped.filter(s => s.done).map(s => s.key).sort(), ['001', '004']);
    assert.match(p.skipped.find(s => s.key === '004').reason, /phim[\\/]004\.mp4/);
    // "Làm lại cảnh đã chọn" still makes a new version on purpose.
    assert.deepEqual(scenes.plan(dir, { mode: 'selected', keys: ['001'] }).jobs.map(j => j.key), ['001']);
});

test('a video made but not saved (SAVE_FAILED) is downloaded again without a new generation', async t => {
    const dir = project(tempDir()); t.after(() => removeTemp(dir));
    // Re-run of a done scene whose save failed: the scene keeps its old video, the link is kept.
    scenes.markRunning(dir, '001', 'acc');
    scenes.markFailed(dir, '001', 'acc', Object.assign(new Error('SAVE_FAILED: EPERM'), { code: 'SAVE_FAILED', downloadUrls: ['data:video/mp4;base64,bmV3'] }));
    let s = scenes.list(dir).scenes.find(x => x.key === '001');
    assert.equal(s.status, 'done'); assert.equal(s.lastAttempt.code, 'SAVE_FAILED'); assert.deepEqual(s.lastAttempt.downloadUrls, ['data:video/mp4;base64,bmV3']);
    const r = await scenes.redownload(dir, '001');
    assert.deepEqual(r.files, ['001_(2).mp4']);
    assert.equal(fs.readFileSync(path.join(dir, 'Videos', '001_(2).mp4'), 'utf8'), 'new');
    s = scenes.list(dir).scenes.find(x => x.key === '001');
    assert.equal(s.lastAttempt.status, 'done'); assert.equal(s.videos.length, 3);
    await assert.rejects(scenes.redownload(dir, '001'), /không có video nào chờ tải lại/);
});
