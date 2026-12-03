// Scenes of a project and where each one stands:
//   done     – a video exists in Videos/ (001.mp4, 001_2.mp4, 001_(1).mp4 … all belong to 001)
//   running  – submitted from this backend session and not finished yet
//   missing  – one or more of its Reference IDs has no approved image
//   error    – the last attempt failed for a content / unknown reason (needs an explicit re-run)
//   ready    – everything is there and no video yet
// The journal (.vidora/runs.json) is written after every attempt so a closed app, a restart or a
// pause continues where it stopped: "Chạy" only submits ready scenes and never redoes done ones.
// An error turns back into ready once something it depended on changed (a reference image was
// approved or the scene prompt was edited after the error).
const fs = require('fs');
const path = require('path');
const XLSX = require('xlsx');
const scanner = require('./projectScanner');
const sheets = require('./projectSheets');
const references = require('./projectReferences');
const durations = require('./public/videoDurations');

const RUNS_FILE = 'runs.json';
const EDITS_FILE = 'scenes.json';
const VIDEO = /\.mp4$/i;
// Attempts that were not the scene's fault: stopped, account trouble, Google busy.
const INTERRUPTED = new Set(['cancelled', 'account', 'temporary']);
const running = new Map(); // `${root}|${key}` -> { at, account }
const fail = (message, httpStatus = 400) => { throw Object.assign(new Error(message), { httpStatus }); };

function readJson(file, fallback) { try { return { ...fallback, ...JSON.parse(fs.readFileSync(file, 'utf8')) }; } catch (_) { return { ...fallback }; } }
function writeJson(file, value) {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    require('./fileRetry').writeAtomic(file, JSON.stringify(value, null, 2));
}
const runsPath = root => path.join(root, scanner.META_DIR, RUNS_FILE);
const editsPath = root => path.join(root, scanner.META_DIR, EDITS_FILE);
const readRuns = root => readJson(runsPath(root), { scenes: {} });
const readEdits = root => readJson(editsPath(root), { prompts: {} });

// "001.mp4", "001_2.mp4", "001_(1).mp4" -> "001"
function videoKey(name) {
    const base = path.basename(name, path.extname(name));
    const match = /^(.+?)(?:_\d+)?(?:_\(\d+\))?$/.exec(base);
    return match ? match[1] : base;
}
function videos(dir) {
    const map = new Map();
    if (!dir) return map;
    let entries = [];
    try { entries = fs.readdirSync(dir, { withFileTypes: true }); } catch (_) { return map; }
    for (const entry of entries) {
        if (!entry.isFile() || !VIDEO.test(entry.name)) continue;
        const full = path.join(dir, entry.name), stat = fs.statSync(full);
        if (!stat.size) continue;
        const key = videoKey(entry.name);
        if (!map.has(key)) map.set(key, []);
        map.get(key).push({ name: entry.name, path: full, size: stat.size, mtime: stat.mtimeMs });
    }
    const stem = name => path.basename(name, path.extname(name));
    for (const list of map.values()) list.sort((a, b) => stem(a.name).localeCompare(stem(b.name), undefined, { numeric: true }));
    return map;
}

function context(rootInput) {
    const manifest = scanner.scan(rootInput);
    if (!manifest.items.videoPrompts.found) fail('Dự án chưa có danh sách cảnh (file prompt video).');
    const { scenes, sheet } = sheets.readScenes(manifest.items.videoPrompts.path);
    const refs = references.list(manifest.root);
    const item = manifest.items.videosDir;
    const videosDir = item.found ? item.path : null;
    // Every video folder of the project (Videos, phim…): a scene with a video in any of them is done.
    const videoDirs = [...new Set([videosDir, ...(item.candidates || []).map(c => c.path)].filter(Boolean).map(d => path.resolve(d)))];
    return { manifest, root: manifest.root, scenes, sheet, refs, videosDir, videoDirs };
}
// Videos of all folders, the folder chosen in "Lưu video vào" first.
function videosIn(dirs) {
    const map = new Map();
    for (const dir of dirs) for (const [key, list] of videos(dir)) map.set(key, [...(map.get(key) || []), ...list]);
    return map;
}

// Typical seconds from start to saved video in this project (median of recent successes), so
// the screen can show an estimated progress bar. null until one scene has finished.
function typicalSeconds(runs) {
    const spans = [];
    for (const entry of Object.values(runs.scenes || {})) {
        let started = null;
        for (const a of entry.attempts || []) {
            if (a.status === 'running') started = Date.parse(a.at);
            else if (a.status === 'done' && started) { const s = (Date.parse(a.at) - started) / 1000; if (s > 5 && s < 3600) spans.push({ at: Date.parse(a.at), s }); started = null; }
            else started = null;
        }
    }
    const recent = spans.sort((a, b) => b.at - a.at).slice(0, 30).map(x => x.s).sort((a, b) => a - b);
    return recent.length ? Math.round(recent[Math.floor(recent.length / 2)]) : null;
}
function progressOf(root, key) {
    const entry = running.get(`${root}|${key}`);
    if (!entry) return null;
    const p = entry.progress || {};
    return { startedAt: entry.at, account: entry.account || null, beat: entry.beat || entry.at, stage: p.stage || 'start', stageAt: p.stageAt || entry.at,
        uploaded: p.uploaded ?? null, uploadTotal: p.uploadTotal ?? null, renderAt: p.renderAt || null, polls: p.polls || 0, retries: p.retries || 0, lastError: p.lastError || null };
}
// Called (through jobProgress) while a scene runs: upload i/n, submit, render polling, retry, save.
function progress(root, key, stage, info = {}) {
    const entry = running.get(`${root}|${key}`);
    if (!entry) return;
    const now = Date.now(), p = entry.progress || (entry.progress = { retries: 0 });
    entry.beat = now;
    const set = value => { if (p.stage !== value) { p.stage = value; p.stageAt = now; } };
    if (stage === 'upload') { set('upload'); p.uploaded = info.done; p.uploadTotal = info.total; }
    else if (stage === 'video-submit') set('submit');
    else if (stage === 'video-submit-accepted') { set('render'); p.renderAt = now; p.polls = 0; }
    else if (stage === 'render-poll') { if (p.stage !== 'render') { set('render'); p.renderAt = now; } p.polls = info.polls || 0; }
    else if (stage === 'attempt-error') { p.retries = (p.retries || 0) + 1; p.lastError = String(info.category || info.code || '').slice(0, 80) || null; set('retry'); }
    else if (stage === 'save') set('save');
}

function lastAttempt(entry) { return entry && entry.attempts && entry.attempts.length ? entry.attempts[entry.attempts.length - 1] : null; }

// Every scene with its status, prompt (edited one wins), images and last error.
function list(rootInput, { model } = {}) {
    const { manifest, root, scenes, sheet, refs, videosDir, videoDirs } = context(rootInput);
    const runs = readRuns(root), edits = readEdits(root);
    const files = videosIn(videoDirs);
    const byId = new Map(refs.references.map(r => [r.id, r]));
    const limit = model ? durations.maxImages(model) : null;
    const out = scenes.map(scene => {
        const entry = runs.scenes[scene.key];
        const last = lastAttempt(entry);
        const promptEdits = edits.prompts[scene.key] || [];
        const prompt = promptEdits.length ? promptEdits[promptEdits.length - 1].prompt : scene.prompt;
        const images = scene.refs.map(id => { const ref = byId.get(id); return { id, path: ref?.active?.path || null, status: ref ? ref.status : 'missing', mtime: ref?.active?.mtime || 0, flagged: !!ref?.flag, replacing: !!ref?.replacing }; });
        const missingRefs = images.filter(i => !i.path).map(i => i.id);
        const reviewRefs = images.filter(i => i.path && i.replacing).map(i => i.id);
        const done = files.get(scene.key) || [];
        let status;
        if (running.has(`${root}|${scene.key}`)) status = 'running';
        else if (done.length) status = 'done';
        else if (missingRefs.length) status = 'missing';
        // A new image for one of its references waits for approval: do not spend credit on the old one.
        else if (reviewRefs.length) status = 'review';
        else if (last && last.status === 'error') {
            const errorAt = Date.parse(last.at) || 0;
            const changed = images.some(i => i.mtime > errorAt) || promptEdits.some(e => Date.parse(e.at) > errorAt);
            status = changed ? 'ready' : 'error';
        } else status = 'ready';
        const tooMany = limit !== null && images.length > limit;
        return {
            progress: status === 'running' ? progressOf(root, scene.key) : null,
            key: scene.key, segment: scene.segment, row: scene.row, summary: scene.summary, note: scene.note,
            prompt, sheetPrompt: scene.prompt, promptEdited: promptEdits.length > 0,
            duration: scene.duration, refs: scene.refs, images, missingRefs, reviewRefs, status,
            videos: done.map(v => ({ name: v.name, path: v.path, size: v.size, mtime: v.mtime })),
            lastAttempt: last, attempts: entry?.attempts?.length || 0,
            fixedAfterError: !!(last && last.status === 'error' && status === 'ready' && !done.length),
            tooManyImages: tooMany ? { count: images.length, max: limit } : null,
            duplicate: scene.duplicate
        };
    });
    const counts = { total: out.length, done: 0, ready: 0, missing: 0, review: 0, error: 0, running: 0 };
    for (const scene of out) counts[scene.status]++;
    return { root, name: manifest.name, sheet, ready: manifest.ready, videosDir, scenes: out, counts, referenceCounts: refs.counts, now: Date.now(), typicalSeconds: typicalSeconds(runs) };
}

// Which scenes a button sends, as ready-to-submit generation payloads.
//   mode 'pending'  – "Chạy": ready scenes only
//   mode 'errors'   – "Làm lại các cảnh lỗi": scenes whose last attempt failed (images complete)
//   mode 'selected' – "Làm lại cảnh này / các cảnh đã chọn": the given keys, even done ones
//   mode 'chosen'   – "Chạy cảnh đã chọn": the given keys, but a scene that already has a video
//                     (in Videos, phim… any video folder) is skipped, never made twice
function plan(rootInput, { mode = 'pending', keys = [], model = 'omi-1.2', limit } = {}) {
    if (!['pending', 'errors', 'selected', 'chosen'].includes(mode)) fail('Chế độ chạy không hợp lệ.');
    const state = list(rootInput, { model });
    const wanted = new Set((Array.isArray(keys) ? keys : []).map(String));
    const jobs = [], skipped = [];
    for (const scene of state.scenes) {
        let pick;
        // "pending" with keys = only those scenes (a single "▶ Chạy" must never start the whole list).
        if (mode === 'pending') pick = scene.status === 'ready' && (!wanted.size || wanted.has(scene.key) || wanted.has(scene.segment));
        else if (mode === 'errors') pick = !!scene.lastAttempt && scene.lastAttempt.status === 'error' && !scene.videos.length;
        else pick = wanted.has(scene.key) || wanted.has(scene.segment);
        if (!pick) continue;
        if (scene.status === 'running') { skipped.push({ key: scene.key, reason: 'Đang chạy' }); continue; }
        if (mode === 'chosen' && scene.videos.length) { skipped.push({ key: scene.key, reason: `Đã có video (${path.relative(state.root, scene.videos[0].path)})`, done: true }); continue; }
        if (scene.missingRefs.length) { skipped.push({ key: scene.key, reason: `Thiếu ảnh: ${scene.missingRefs.join(', ')}` }); continue; }
        if (scene.reviewRefs.length) { skipped.push({ key: scene.key, reason: `Chờ duyệt ảnh mới: ${scene.reviewRefs.join(', ')}` }); continue; }
        if (scene.tooManyImages) { skipped.push({ key: scene.key, reason: `Cần ${scene.tooManyImages.count} ảnh, model chỉ nhận ${scene.tooManyImages.max}` }); continue; }
        const fit = durations.fit(model, scene.duration, { textVideo: !scene.images.length });
        jobs.push({
            key: scene.key, segment: scene.segment, summary: scene.summary,
            data: {
                prompt: scene.prompt, mode: scene.images.length ? 'image-to-video' : 'text-to-video',
                videoModel: model, videoDuration: fit.seconds, segment: scene.segment,
                ...(scene.images.length ? { referencePaths: scene.images.map(i => i.path) } : {}),
                project: { root: state.root, kind: 'scene', id: scene.key, force: mode === 'errors' || mode === 'selected' }
            }
        });
        if (limit && jobs.length >= limit) break;
    }
    return { root: state.root, mode, model, jobs, skipped, counts: state.counts };
}

function find(rootInput, key) {
    const state = list(rootInput);
    const scene = state.scenes.find(s => s.key === String(key) || s.segment === String(key));
    if (!scene) fail(`Không có cảnh ${key} trong dự án.`);
    return { state, scene };
}

function record(root, key, attempt) {
    const runs = readRuns(root);
    const entry = runs.scenes[key] || { attempts: [] };
    entry.attempts = [...entry.attempts, { ...attempt, at: new Date().toISOString() }].slice(-50);
    runs.scenes[key] = entry;
    writeJson(runsPath(root), runs);
}

// Called by projectJobs when the queue starts / finishes a scene.
function markRunning(root, key, account) { running.set(`${root}|${key}`, { at: Date.now(), account }); record(root, key, { status: 'running', account: account || null }); }
function markDone(root, key, account, files) { running.delete(`${root}|${key}`); record(root, key, { status: 'done', account: account || null, files }); }
function markFailed(root, key, account, error) {
    running.delete(`${root}|${key}`);
    const explanation = (() => { try { return require('./contentErrors').explain(error); } catch (_) { return null; } })();
    const category = explanation?.category || (error?.message === 'STOPPED_BY_USER' ? 'cancelled' : 'other');
    const redact = (() => { try { return require('./adminDebug').redact; } catch (_) { return v => v; } })();
    record(root, key, {
        status: INTERRUPTED.has(category) ? 'interrupted' : 'error', account: account || null,
        code: error?.code ?? null, publicCode: explanation?.publicCode || null, reason: explanation?.reason || null,
        category, title: explanation?.title || null, hint: explanation?.hint || null,
        message: String(redact(error?.message || String(error || ''))).slice(0, 1000),
        ...(Array.isArray(error?.downloadUrls) && error.downloadUrls.length ? { downloadUrls: error.downloadUrls.slice(0, 4) } : {})
    });
}
function isRunning(root, key) { return running.has(`${root}|${key}`); }

function savePrompt(rootInput, key, prompt) {
    const { state, scene } = find(rootInput, key);
    if (typeof prompt !== 'string' || !prompt.trim()) fail('Prompt không được để trống.');
    if (prompt.length > 30000) fail('Prompt quá dài (tối đa 30.000 ký tự).');
    const edits = readEdits(state.root);
    edits.prompts[scene.key] = [...(edits.prompts[scene.key] || []), { prompt: prompt.trim(), at: new Date().toISOString() }].slice(-30);
    writeJson(editsPath(state.root), edits);
    return edits.prompts[scene.key];
}

// "Ghi vào Excel": copies the edited prompts into the scene sheet. The original file is first
// copied to .vidora/backup/ so nothing is lost.
function writeBack(rootInput) {
    const manifest = scanner.scan(rootInput);
    const file = manifest.items.videoPrompts.path;
    if (!manifest.items.videoPrompts.found) fail('Dự án chưa có danh sách cảnh.');
    const edits = readEdits(manifest.root);
    const { scenes, sheet } = sheets.readScenes(file);
    const changes = scenes.filter(s => edits.prompts[s.key]?.length);
    if (!changes.length) return { written: 0 };
    const backupDir = path.join(manifest.root, scanner.META_DIR, 'backup');
    fs.mkdirSync(backupDir, { recursive: true });
    const stamp = new Date().toISOString().replace(/[-:]/g, '').replace('T', '-').slice(0, 15);
    const backup = path.join(backupDir, `${path.basename(file, path.extname(file))}__${stamp}${path.extname(file)}`);
    fs.copyFileSync(file, backup);
    const book = XLSX.readFile(file, { cellStyles: true });
    const ws = book.Sheets[sheet];
    const range = XLSX.utils.decode_range(ws['!ref']);
    let promptCol = null;
    for (let r = range.s.r; r <= Math.min(range.e.r, range.s.r + 99) && promptCol === null; r++) {
        for (let c = range.s.c; c <= range.e.c; c++) {
            const cell = ws[XLSX.utils.encode_cell({ r, c })];
            if (cell && require('./promptImport').isPromptHeader(cell.w ?? cell.v)) { promptCol = c; break; }
        }
    }
    if (promptCol === null) fail('Không tìm thấy cột prompt để ghi.');
    for (const scene of changes) {
        const list = edits.prompts[scene.key];
        ws[XLSX.utils.encode_cell({ r: scene.row - 1, c: promptCol })] = { t: 's', v: list[list.length - 1].prompt };
    }
    XLSX.writeFile(book, file);
    return { written: changes.length, backup };
}

// Bumps a counter whenever the project's folders or sheets change, so the UI refreshes itself.
const watchers = new Map();
function watch(rootInput) {
    const manifest = scanner.scan(rootInput);
    const root = manifest.root;
    let entry = watchers.get(root);
    if (entry) return entry.version;
    entry = { version: 1, handles: [] };
    const bump = () => { entry.version++; };
    const dirs = new Set();
    for (const key of ['referenceDir', 'pendingDir', 'videosDir']) if (manifest.items[key].found) dirs.add(manifest.items[key].path);
    for (const c of manifest.items.videosDir.candidates || []) dirs.add(c.path); // phim + Videos
    for (const dir of dirs) try { entry.handles.push(fs.watch(dir, { recursive: true }, bump)); } catch (_) {}
    try { entry.handles.push(fs.watch(root, bump)); } catch (_) {}
    for (const handle of entry.handles) { handle.on('error', () => {}); handle.unref?.(); }
    watchers.set(root, entry);
    return entry.version;
}
function unwatchAll() { for (const entry of watchers.values()) for (const h of entry.handles) try { h.close(); } catch (_) {} watchers.clear(); }

function install(app) {
    const reply = (res, error) => res.status(error.httpStatus || 500).json({ success: false, error: error.message });
    const route = (url, handler) => app.post(url, (req, res) => {
        try { return res.set('Cache-Control', 'no-store').json({ success: true, ...handler(req.body || {}) }); } catch (error) { return reply(res, error); }
    });
    route('/api/project/scenes', b => list(b.root, { model: b.model }));
    route('/api/project/scenes/plan', b => plan(b.root, { mode: b.mode, keys: b.keys, model: b.model, limit: b.limit }));
    route('/api/project/scenes/prompt', b => ({ history: savePrompt(b.root, b.key, b.prompt) }));
    route('/api/project/scenes/write-back', b => writeBack(b.root));
    route('/api/project/watch', b => ({ version: watch(b.root) }));
    app.post('/api/project/scenes/redownload', async (req, res) => {
        try { return res.set('Cache-Control', 'no-store').json({ success: true, ...(await redownload(req.body?.root, req.body?.key)) }); } catch (error) { return reply(res, error); }
    });
}

// "⤓ Tải lại video": the video was made but saving it failed (SAVE_FAILED). Download the same
// video again from Google (no new generation, no credit) into the project's video folder.
async function redownload(rootInput, key) {
    const { state, scene } = find(rootInput, key);
    const last = scene.lastAttempt;
    if (!last || last.code !== 'SAVE_FAILED' || !last.downloadUrls?.length) fail(`Cảnh ${scene.key} không có video nào chờ tải lại.`);
    if (!state.videosDir) fail('Dự án chưa có thư mục video.');
    if (isRunning(state.root, scene.key)) fail(`Cảnh ${scene.key} đang chạy.`);
    const saver = require('./mediaSaver'), files = [], errors = [];
    for (let index = 0; index < last.downloadUrls.length; index++) {
        try { files.push((await saver.save({ url: last.downloadUrls[index], account: last.account, type: 'video', folder: state.videosDir, segment: scene.segment, stt: `${scene.key}_${index + 1}`, index, total: last.downloadUrls.length })).filename); }
        catch (error) { errors.push(error.message); }
    }
    if (!files.length) fail(`Không tải lại được video cảnh ${scene.key}: ${errors.join('; ')}. Link của Google có thể đã hết hạn, hãy bấm “Làm lại”.`, 502);
    markDone(state.root, scene.key, last.account, files);
    return { key: scene.key, files };
}

module.exports = { list, plan, savePrompt, writeBack, redownload, markRunning, markDone, markFailed, isRunning, progress, typicalSeconds, readEdits, videoKey, videos, readRuns, watch, unwatchAll, install };
