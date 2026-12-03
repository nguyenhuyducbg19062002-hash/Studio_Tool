// "Phân tích lỗi" tab: every saved Claude analysis of a project, each suggestion as a to-do item.
// States are worked out from the project itself, so nothing has to be ticked by hand:
//   todo     – nothing changed since the analysis
//   edited   – the prompt was saved after the analysis (e.g. "Dùng gợi ý")
//   review   – a new reference image made after the analysis waits in "Ảnh chờ duyệt"
//   done     – a new image was approved / the scene got a new video after the analysis
// The user can also mark an item done or skipped (kept in .vidora/analysis-progress.json) and set
// an analysis aside (moved to .vidora/analysis/_bo/, never deleted).
const fs = require('fs');
const path = require('path');
const scanner = require('./projectScanner');

const PROGRESS = 'analysis-progress.json';
const MANUAL = new Set(['done', 'skipped', 'todo']);
const fail = (message, httpStatus = 400) => { throw Object.assign(new Error(message), { httpStatus }); };
const progressPath = root => path.join(root, scanner.META_DIR, PROGRESS);
const analysisDir = root => path.join(root, scanner.META_DIR, 'analysis');
function readProgress(root) { try { return { items: {}, ...JSON.parse(fs.readFileSync(progressPath(root), 'utf8')) }; } catch (_) { return { items: {} }; } }
function writeProgress(root, value) { fs.mkdirSync(path.dirname(progressPath(root)), { recursive: true }); require('./fileRetry').writeAtomic(progressPath(root), JSON.stringify(value, null, 2)); }
const validFile = name => typeof name === 'string' && /^[\w.-]+\.json$/.test(name);

function book(rootInput) {
    const root = scanner.scan(rootInput).root;
    const analyses = require('./claudeAnalyzer').listAnalyses(root);
    const progress = readProgress(root);
    const refs = require('./projectReferences').list(root);
    const refById = new Map(refs.references.map(r => [r.id, r]));
    let scenes = null, edits = { prompts: {} };
    try { scenes = require('./projectScenes').list(root); edits = require('./projectScenes').readEdits(root); } catch (_) {}
    const sceneByKey = new Map((scenes?.scenes || []).map(s => [s.key, s]));
    const after = (at, created) => (typeof at === 'number' ? at : Date.parse(at)) > created;
    let open = 0;
    const out = analyses.map(a => {
        const created = Date.parse(a.createdAt) || 0, fix = a.result?.fix || {};
        const items = [];
        for (const [index, x] of (fix.referencePrompts || []).entries()) {
            const ref = refById.get(x.id);
            let auto = 'todo';
            if (!ref) auto = 'unknown';
            else if (ref.active && after(ref.active.mtime, created) && !ref.replacing) auto = 'done';
            else if (ref.pending.some(p => after(p.mtime, created))) auto = 'review';
            else if ((ref.promptHistory || []).some(e => after(e.at, created))) auto = 'edited';
            items.push({ key: `ref:${x.id}`, kind: 'ref', id: x.id, index, change: x.change, prompt: x.prompt, auto, status: ref?.status || null });
        }
        for (const [index, x] of (fix.videoPrompts || []).entries()) {
            const scene = sceneByKey.get(x.key);
            let auto = 'todo';
            if (!scene) auto = 'unknown';
            else if (scene.videos.some(v => after(v.mtime, created))) auto = 'done';
            else if (scene.status === 'running') auto = 'running';
            else if ((edits.prompts[scene.key] || []).some(e => after(e.at, created))) auto = 'edited';
            items.push({ key: `scene:${x.key}`, kind: 'scene', id: x.key, index, change: x.change, prompt: x.prompt, auto, status: scene?.status || null });
        }
        if (fix.appIssue && a.result?.cause === 'app') items.push({ key: 'app', kind: 'app', change: fix.appIssue, auto: 'todo' });
        for (const item of items) {
            const manual = progress.items[`${a.file}|${item.key}`];
            item.manual = manual?.state || null;
            item.state = manual && manual.state !== 'todo' ? manual.state : item.auto;
        }
        const left = items.filter(i => !['done', 'skipped', 'unknown'].includes(i.state)).length;
        open += left;
        return { ...a, items, left };
    });
    return { root, analyses: out, open };
}

function mark(rootInput, file, key, state) {
    const root = scanner.scan(rootInput).root;
    if (!validFile(file) || !fs.existsSync(path.join(analysisDir(root), file))) fail('Không tìm thấy phân tích này.');
    if (typeof key !== 'string' || !key || key.length > 200) fail('Việc cần làm không hợp lệ.');
    if (!MANUAL.has(state)) fail('Trạng thái không hợp lệ.');
    const progress = readProgress(root);
    if (state === 'todo') delete progress.items[`${file}|${key}`];
    else progress.items[`${file}|${key}`] = { state, at: new Date().toISOString() };
    writeProgress(root, progress);
    return { success: true };
}

// "Cất phân tích": out of the list, kept in analysis/_bo/.
function archive(rootInput, file) {
    const root = scanner.scan(rootInput).root;
    const source = path.join(analysisDir(root), String(file || ''));
    if (!validFile(file) || !fs.existsSync(source)) fail('Không tìm thấy phân tích này.');
    const dir = path.join(analysisDir(root), '_bo'); fs.mkdirSync(dir, { recursive: true });
    let target = path.join(dir, file), n = 1;
    while (fs.existsSync(target)) target = path.join(dir, `${path.basename(file, '.json')}_(${n++}).json`);
    require('./fileRetry').renameSync(source, target);
    return { success: true, path: target };
}

function install(app) {
    const reply = (res, error) => res.status(error.httpStatus || 500).json({ success: false, error: error.message });
    app.post('/api/project/analysis-book', (req, res) => { try { res.set('Cache-Control', 'no-store').json({ success: true, ...book(req.body?.root) }); } catch (e) { reply(res, e); } });
    app.post('/api/project/analysis-book/mark', (req, res) => { try { res.json(mark(req.body?.root, req.body?.file, req.body?.key, req.body?.state)); } catch (e) { reply(res, e); } });
    app.post('/api/project/analysis-book/archive', (req, res) => { try { res.json(archive(req.body?.root, req.body?.file)); } catch (e) { reply(res, e); } });
}

module.exports = { book, mark, archive, install };
