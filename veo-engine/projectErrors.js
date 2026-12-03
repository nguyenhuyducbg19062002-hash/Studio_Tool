// Error side of a project.
//  E1 – every scene attempt is recorded in .vidora/requests/<scene>__<time>.json: the prompt as
//       sent, the image files sent (name, size, time), model / length / ratio / account, each
//       reference upload, the stage that failed and Google's raw answer. No cookie / token.
//       Simple "app" checks run on each record (image missing, @ID in the prompt not sent…).
//  E2 – suspects: a reference image that appears in a successful scene is "clean"; in a failed
//       scene, the images that never succeeded are suspects (celebrity errors: CHAR-* only).
//       An upload rejected for one exact file names that file for certain. Celebrity / input
//       image suspects are flagged automatically (source 'auto'); the image is NOT moved.
const fs = require('fs');
const path = require('path');
const scanner = require('./projectScanner');

const REQUESTS = 'requests';
const stamp = () => new Date().toISOString().replace(/[-:]/g, '').replace('T', '-').replace(/\..+/, '');
const redact = value => { try { return require('./adminDebug').redact(value); } catch (_) { return value; } };

function errorInfo(error) {
    if (!error) return null;
    let explanation = null;
    try { explanation = require('./contentErrors').explain(error); } catch (_) {}
    let google = null;
    try { google = require('./googleErrorDetails').details(error); } catch (_) {}
    return {
        code: error.code ?? null, publicCode: explanation?.publicCode || null, reason: explanation?.reason || null,
        category: explanation?.category || null, title: explanation?.title || null,
        message: String(redact(error.message || String(error))).slice(0, 2000), google: google || null
    };
}

// Which kind of reference problem a failure points to.
function failureType(attempt) {
    const text = `${attempt?.publicCode || ''} ${attempt?.reason || ''} ${attempt?.code || ''} ${attempt?.message || ''}`.toUpperCase();
    if (/PROMINENT|CELEBRIT|PUBLIC_FIGURE|FAMOUS/.test(text)) return 'celebrity';
    if (/IP_INPUT_IMAGE|INPUT_IMAGE/.test(text)) return 'input';
    return 'other';
}

// ---------- E1: request records ----------
function appChecks({ prompt, refs, sent, maxImages }) {
    const issues = [];
    const sentIds = new Set(sent.map(s => s.id));
    for (const ref of refs) if (!sentIds.has(ref)) issues.push({ code: 'REFERENCE_NOT_SENT', message: `Ảnh ${ref} có trong Reference IDs nhưng không được gửi.` });
    for (const s of sent) if (!s.exists) issues.push({ code: 'REFERENCE_FILE_MISSING', message: `File ảnh ${s.name} không còn trên đĩa lúc gửi.` });
    const names = sent.map(s => s.path); if (new Set(names).size !== names.length) issues.push({ code: 'DUPLICATE_IMAGE', message: 'Cùng một file ảnh được gửi hai lần.' });
    if (maxImages && sent.length > maxImages) issues.push({ code: 'TOO_MANY_IMAGES', message: `Gửi ${sent.length} ảnh, model chỉ nhận ${maxImages}.` });
    const mentioned = [...new Set((String(prompt || '').match(/@([A-Z][A-Z0-9]*(?:-[A-Z0-9]+)+)/g) || []).map(m => m.slice(1)))];
    const missingBinding = mentioned.filter(id => !sentIds.has(id));
    if (missingBinding.length) issues.push({ code: 'PROMPT_ID_NOT_SENT', message: `Prompt gọi ${missingBinding.map(i => '@' + i).join(', ')} nhưng ảnh không được gửi kèm.` });
    return issues;
}

function startRequest(root, scene, data, account) {
    const durations = require('./public/videoDurations');
    const sent = (data.referencePaths || []).map(file => {
        let stat = null; try { stat = fs.statSync(file); } catch (_) {}
        return { id: require('./referenceFolder').fileId(path.basename(file)), name: path.basename(file), path: file, exists: !!stat, size: stat?.size ?? null, mtime: stat ? new Date(stat.mtimeMs).toISOString() : null };
    });
    const record = {
        key: scene.key, segment: scene.segment, startedAt: new Date().toISOString(), account: account || null,
        model: data.videoModel || null, duration: data.videoDuration ?? null, scriptDuration: scene.duration ?? null, aspectRatio: data.aspectRatio || null, mode: data.mode || null,
        prompt: data.prompt, promptEdited: !!scene.promptEdited, refs: scene.refs, sent: sent.map(({ path: _, ...s }) => s), uploads: [], stage: sent.length ? 'upload' : 'generate'
    };
    record.appChecks = appChecks({ prompt: data.prompt, refs: scene.refs, sent, maxImages: data.videoModel ? durations.maxImages(data.videoModel) : null });
    return {
        record,
        hooks: {
            upload(file, error) { record.uploads.push({ id: require('./referenceFolder').fileId(path.basename(file)), name: path.basename(file), ok: !error, error: errorInfo(error) }); },
            stage(value) { record.stage = value; }
        },
        finish(result) {
            record.finishedAt = new Date().toISOString();
            Object.assign(record, result);
            const dir = path.join(root, scanner.META_DIR, REQUESTS);
            fs.mkdirSync(dir, { recursive: true });
            const file = path.join(dir, `${scene.key}__${stamp()}.json`);
            try { require('./fileRetry').writeAtomic(file, JSON.stringify(record, null, 2)); } catch (_) {}
            return record;
        }
    };
}

function listRequests(rootInput, key) {
    const root = scanner.scan(rootInput).root;
    const dir = path.join(root, scanner.META_DIR, REQUESTS);
    let names = [];
    try { names = fs.readdirSync(dir).filter(n => n.endsWith('.json') && (!key || n.startsWith(`${key}__`))); } catch (_) {}
    return names.sort().map(n => { try { return JSON.parse(fs.readFileSync(path.join(dir, n), 'utf8')); } catch (_) { return null; } }).filter(Boolean);
}

// ---------- E2: suspects ----------
function analyze(rootInput) {
    const scenesMod = require('./projectScenes');
    const state = scenesMod.list(rootInput);
    const root = state.root;
    const clean = new Set();
    for (const scene of state.scenes) if (scene.videos.length) for (const id of scene.refs) clean.add(id);
    const lastRequest = new Map();
    for (const r of listRequests(root)) lastRequest.set(r.key, r);
    const suspects = new Map(), unexplained = [], failures = [];
    for (const scene of state.scenes) {
        const last = scene.lastAttempt;
        if (!last || last.status !== 'error' || scene.videos.length) continue;
        const type = failureType(last), failedAt = Date.parse(last.at) || 0;
        // Images replaced after the failure are not blamed for it any more.
        const current = scene.images.filter(i => !(i.mtime > failedAt));
        const request = lastRequest.get(scene.key);
        const rejectedUpload = request && request.stage === 'upload' ? request.uploads.find(u => !u.ok && u.id) : null;
        let ids, certain = false;
        if (rejectedUpload && current.some(i => i.id === rejectedUpload.id)) { ids = [rejectedUpload.id]; certain = true; }
        else ids = current.map(i => i.id).filter(id => !clean.has(id) && (type !== 'celebrity' || /^CHAR-/.test(id)));
        const failure = { key: scene.key, type, publicCode: last.publicCode, title: last.title, at: last.at, suspects: ids, certain, appIssues: request?.appChecks || [] };
        failures.push(failure);
        if (!ids.length) { unexplained.push({ key: scene.key, type, verdict: failure.appIssues.length ? 'app' : 'prompt_or_combination', appIssues: failure.appIssues }); continue; }
        for (const id of ids) {
            const entry = suspects.get(id) || { id, types: {}, scenes: [], certain: false, publicCode: null };
            entry.scenes.push(scene.key); entry.types[type] = (entry.types[type] || 0) + 1;
            entry.certain = entry.certain || certain; entry.publicCode = entry.publicCode || last.publicCode;
            suspects.set(id, entry);
        }
    }
    const ranked = [...suspects.values()].map(s => ({ ...s, type: Object.entries(s.types).sort((a, b) => b[1] - a[1])[0][0] })).sort((a, b) => Number(b.certain) - Number(a.certain) || b.scenes.length - a.scenes.length || a.id.localeCompare(b.id));
    return { root, cleanCount: clean.size, failures, suspects: ranked, unexplained };
}

// Flags celebrity / input-image suspects automatically and drops automatic flags that the
// latest results clear (the image succeeded somewhere since). Manual flags are never touched.
function autoFlag(rootInput) {
    const refs = require('./projectReferences');
    const result = analyze(rootInput);
    const state = refs.readState(result.root);
    const flagged = [], cleared = [];
    const wanted = new Map(result.suspects.filter(s => s.type === 'celebrity' || s.type === 'input' || s.certain).map(s => [s.id, s]));
    for (const [id, s] of wanted) {
        const current = state.flags[id];
        if (current && current.source === 'manual') continue;
        if (current && s.scenes.every(k => current.scenes.includes(k))) continue;
        refs.flag(result.root, id, { type: s.type === 'other' ? 'input' : s.type, code: s.publicCode, scenes: s.scenes, source: 'auto', note: s.certain ? 'Google từ chối đúng ảnh này khi upload.' : `Chỉ có trong cảnh lỗi, chưa từng có trong cảnh thành công (${s.scenes.length} cảnh lỗi).` });
        flagged.push(id);
    }
    for (const [id, flag] of Object.entries(state.flags)) if (flag.source === 'auto' && !wanted.has(id)) { refs.unflag(result.root, id); cleared.push(id); }
    return { ...result, flagged, cleared };
}

// "Xuất báo cáo lỗi": everything needed to look at one scene (or all failed scenes) later.
function report(rootInput, key) {
    const scenes = require('./projectScenes').list(rootInput);
    const root = scenes.root;
    const keys = key ? [String(key)] : scenes.scenes.filter(s => s.lastAttempt?.status === 'error').map(s => s.key);
    let analyses = [];
    try { analyses = require('./claudeAnalyzer').listAnalyses(root).filter(a => !key || a.target?.key === key || (a.target?.scenes || []).includes(key)); } catch (_) {}
    return {
        project: scenes.name, root, createdAt: new Date().toISOString(),
        scenes: keys.map(k => { const s = scenes.scenes.find(x => x.key === k); return s ? { key: s.key, status: s.status, summary: s.summary, refs: s.refs, prompt: s.prompt, lastAttempt: s.lastAttempt, requests: listRequests(root, s.key).slice(-5) } : null; }).filter(Boolean),
        suspects: analyze(root), analyses
    };
}

// ---------- E5: probes (one image per short video, on request only) ----------
const probesPath = root => path.join(root, scanner.META_DIR, 'probes.json');
function readProbes(root) { try { return JSON.parse(fs.readFileSync(probesPath(root), 'utf8')); } catch (_) { return {}; } }
function probePrompt(id) {
    const kind = /^CHAR-/.test(id) ? 'The person from the reference image stands in a plain, softly lit room and turns their head slowly toward the camera.'
        : /^LOC-/.test(id) ? 'A slow, steady camera pan across the place shown in the reference image, natural light, no people.'
        : 'The object from the reference image rests on a plain table; the camera slowly circles it.';
    return `Cinematic live-action video, 16:9, 4 seconds. ${kind} Natural colours, no text, no logos. Use the supplied image as the authoritative visual reference.`;
}
// Probes need the shortest native length: Omi 1.2, 4 s.
function probePlan(rootInput, ids) {
    const refs = require('./projectReferences').list(rootInput);
    const jobs = [], skipped = [];
    for (const id of (Array.isArray(ids) ? ids : []).map(v => String(v).toUpperCase())) {
        const ref = refs.references.find(r => r.id === id);
        if (!ref?.active) { skipped.push({ id, reason: 'Chưa có ảnh' }); continue; }
        jobs.push({ key: id, data: { prompt: probePrompt(id), mode: 'image-to-video', videoModel: 'omi-1.2', videoDuration: 4, referencePaths: [ref.active.path], project: { root: refs.root, kind: 'probe', id } } });
    }
    return { root: refs.root, jobs, skipped };
}
// A probe that Google blocks for a celebrity / input reason confirms the image; one that passes
// clears an automatic flag for that image.
function recordProbe(root, id, image, error) {
    const all = readProbes(root);
    const info = error ? errorInfo(error) : null;
    const category = info?.category;
    const outcome = !error ? 'passed' : (category === 'content' || /PUBLIC_ERROR/.test(info?.publicCode || '')) ? 'blocked' : 'inconclusive';
    const entry = { at: new Date().toISOString(), image: path.basename(image), outcome, error: info };
    all[id] = [...(all[id] || []), entry].slice(-20);
    try { require('./fileRetry').writeAtomic(probesPath(root), JSON.stringify(all, null, 2)); } catch (_) {}
    const refs = require('./projectReferences');
    try {
        if (outcome === 'blocked') {
            const type = failureType(info);
            refs.flag(root, id, { type: type === 'other' ? 'input' : type, code: info.publicCode || info.code, source: 'probe', note: `Đã thử riêng ảnh ${entry.image}: Google chặn (${info.publicCode || info.code || 'lỗi nội dung'}).` });
        } else if (outcome === 'passed') {
            const flag = refs.readState(root).flags[id];
            if (flag && flag.source === 'auto') refs.unflag(root, id);
        }
    } catch (_) {}
    return entry;
}

function install(app) {
    const route = (url, handler) => app.post(url, (req, res) => {
        try { return res.set('Cache-Control', 'no-store').json({ success: true, ...handler(req.body || {}) }); } catch (error) { return res.status(error.httpStatus || 500).json({ success: false, error: error.message }); }
    });
    route('/api/project/errors', b => autoFlag(b.root));
    route('/api/project/requests', b => ({ requests: listRequests(b.root, b.key) }));
    route('/api/project/report', b => ({ report: report(b.root, b.key) }));
    route('/api/project/probes/plan', b => probePlan(b.root, b.ids));
    route('/api/project/probes', b => ({ probes: readProbes(scanner.scan(b.root).root) }));
}

module.exports = { probePlan, probePrompt, recordProbe, readProbes, startRequest, listRequests, analyze, autoFlag, report, appChecks, errorInfo, failureType, install };
