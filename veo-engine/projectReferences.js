// Reference images of a project. Each Reference ID (CHAR-DANIEL-1, LOC-10…) has:
//   - approved versions in "Ảnh tham chiếu/" (the newest one, or a pinned one, is used for video),
//   - pending versions in "Ảnh chờ duyệt/" (AI results waiting for Duyệt / Bỏ),
//   - an optional flag (suspected celebrity / rejected input / other error) with the failed scenes,
//   - an edited prompt history (the sheet stays untouched).
// Nothing is deleted or overwritten: replaced images go to _cu/, rejected ones to _bo/ and a
// flagged image goes to _loi/ only once a new image for the same ID has been approved.
const fs = require('fs');
const path = require('path');
const scanner = require('./projectScanner');
const sheets = require('./projectSheets');
const { fileId } = require('./referenceFolder');

const IMAGE_EXT = ['.png', '.jpg', '.jpeg', '.webp'];
const STATE_FILE = 'references.json';
const FLAG_TYPES = { celebrity: 'Người nổi tiếng', input: 'Ảnh đầu vào bị từ chối', other: 'Lỗi khác' };
const MAX_UPLOAD = 25 * 1024 * 1024;
const fail = (message, httpStatus = 400, code) => { throw Object.assign(new Error(message), { httpStatus, ...(code ? { code } : {}) }); };
const stamp = (date = new Date()) => date.toISOString().replace(/[-:]/g, '').replace('T', '-').slice(0, 15);
const safe = value => String(value || '').replace(/[\\/:*?"<>|\x00-\x1f]/g, '_').slice(0, 60);

function statePath(root) { return path.join(root, scanner.META_DIR, STATE_FILE); }
function readState(root) {
    try {
        const value = JSON.parse(fs.readFileSync(statePath(root), 'utf8'));
        return { pinned: {}, flags: {}, prompts: {}, faces: {}, history: [], ...value };
    } catch (_) { return { pinned: {}, flags: {}, prompts: {}, faces: {}, history: [] }; }
}
function writeState(root, state) {
    const file = statePath(root);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    state.history = (state.history || []).slice(-500);
    require('./fileRetry').writeAtomic(file, JSON.stringify(state, null, 2));
}
function log(state, entry) { state.history.push({ ...entry, at: new Date().toISOString() }); }

// Image files of a folder (and its sub-folders), skipping the app's own _loi/_cu/_bo folders.
function images(dir) {
    const out = [];
    if (!dir) return out;
    const walk = (current, depth) => {
        let entries;
        try { entries = fs.readdirSync(current, { withFileTypes: true }); } catch (_) { return; }
        for (const entry of entries) {
            const full = path.join(current, entry.name);
            if (entry.isDirectory()) { if (depth < 3 && !entry.name.startsWith('_') && !entry.name.startsWith('.')) walk(full, depth + 1); continue; }
            if (!entry.isFile() || !IMAGE_EXT.includes(path.extname(entry.name).toLowerCase())) continue;
            const id = fileId(entry.name);
            const stat = fs.statSync(full);
            out.push({ id, path: full, name: entry.name, relative: path.relative(dir, full), mtime: stat.mtimeMs, size: stat.size });
        }
    };
    walk(dir, 0);
    return out;
}

function inside(parent, child) {
    const relative = path.relative(path.resolve(parent), path.resolve(child));
    return !!relative && !relative.startsWith('..') && !path.isAbsolute(relative);
}

// A free file name in dir: base.ext, base_(1).ext, base_(2).ext…
function freeName(dir, base, ext) {
    for (let n = 0; ; n++) {
        const target = path.join(dir, `${base}${n ? `_(${n})` : ''}${ext}`);
        if (!fs.existsSync(target)) return target;
    }
}
function moveTo(file, dir, base) {
    fs.mkdirSync(dir, { recursive: true });
    const target = freeName(dir, base, path.extname(file).toLowerCase());
    require('./fileRetry').renameSync(file, target);
    return target;
}

function project(root) {
    const manifest = scanner.scan(root);
    const referenceDir = manifest.items.referenceDir.found ? manifest.items.referenceDir.path : null;
    const pendingDir = manifest.items.pendingDir.found ? manifest.items.pendingDir.path : null;
    return { manifest, root: manifest.root, referenceDir, pendingDir };
}

// The list of IDs, in sheet order: reference sheet first, then the id-list txt, then any ID
// a scene needs that neither lists.
function catalogue(manifest) {
    const items = manifest.items, byId = new Map(), warnings = [];
    const add = (id, extra = {}) => { if (!byId.has(id)) byId.set(id, { id, prompt: '', note: '', ...extra }); };
    if (items.referencePrompts.found) {
        try { for (const ref of sheets.readReferences(items.referencePrompts.path).references) add(ref.id, { prompt: ref.prompt, note: ref.note }); }
        catch (error) { warnings.push(error.message); }
    }
    if (items.referenceIdList.found) { try { for (const id of sheets.readIdList(items.referenceIdList.path)) add(id); } catch (error) { warnings.push(error.message); } }
    let scenes = [];
    if (items.videoPrompts.found) {
        try { scenes = sheets.readScenes(items.videoPrompts.path).scenes; } catch (error) { warnings.push(error.message); }
    }
    const uses = new Map();
    for (const scene of scenes) for (const id of scene.refs) { add(id); if (!uses.has(id)) uses.set(id, []); uses.get(id).push(scene.key); }
    return { list: [...byId.values()], uses, scenes, warnings, names: bindingNames(scenes) };
}

// Names from the "REFERENCE BINDING" part of the scene prompts: "@LOC-22 = Naomi's front porch."
// (the first name found for each ID; shown after the ID on its card).
const BINDING = /@([A-Za-z][A-Za-z0-9]*(?:-[A-Za-z0-9]+)+)\s*=\s*([^@\n]+?)\.(?=\s|$)/g;
// Also "the second reference image shows Zora, the young saleswoman, …;" (Nth image = Nth ID of
// the scene's Reference IDs). Generic words ("the place") are skipped.
const ORDINALS = ['first', 'second', 'third', 'fourth', 'fifth', 'sixth', 'seventh', 'eighth', 'ninth', 'tenth'];
const NTH = /\bthe (first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth) reference image shows ([^;.\n]+)/gi;
const GENERIC = /^(?:the |a |an )?(?:place|location|setting|room|object|prop|scene|background)$/i;
function bindingNames(scenes) {
    const names = new Map();
    const put = (id, name) => { name = String(name || '').trim(); if (id && !names.has(id) && name && name.length <= 120 && !GENERIC.test(name)) names.set(id, name); };
    for (const scene of scenes) {
        const prompt = String(scene.prompt || '');
        for (const m of prompt.matchAll(BINDING)) put(m[1].toUpperCase(), m[2]);
        for (const m of prompt.matchAll(NTH)) put((scene.refs || [])[ORDINALS.indexOf(m[1].toLowerCase())], m[2]);
    }
    return names;
}

// Outfit groups: one character in several outfits. Two naming styles:
//   CHAR-ELEANOR-1, CHAR-ELEANOR-2, CHAR-ELEANOR-3   (the lowest number is the main image)
//   CHAR-EZRA, CHAR-EZRA-C02, CHAR-EZRA-C03…          (the ID without suffix is the main image)
// Outfits are made from the main image so the face stays the same. Only CHAR- IDs are grouped.
const OUTFIT = /^(CHAR-.+?)-C?(\d+)$/;
function outfitGroups(ids) {
    const groups = new Map(), all = new Set(ids);
    const add = (stem, id, n) => { if (!groups.has(stem)) groups.set(stem, []); groups.get(stem).push({ id, n }); };
    for (const id of ids) {
        if (!/^CHAR-/.test(id)) continue;
        const m = OUTFIT.exec(id);
        if (m) add(m[1], id, Number(m[2]));
        else add(id, id, 0); // CHAR-EZRA: main image of CHAR-EZRA-C02…
    }
    for (const [stem, members] of groups) if (!members.some(m => m.n === 0) && !all.has(stem) && members.length < 2) groups.delete(stem);
    const baseOf = new Map(), variantsOf = new Map();
    for (const members of groups.values()) {
        if (members.length < 2) continue;
        members.sort((a, b) => a.n - b.n);
        const base = members[0].id;
        variantsOf.set(base, members.slice(1).map(m => m.id));
        for (const m of members.slice(1)) baseOf.set(m.id, base);
    }
    return { baseOf, variantsOf };
}
// The base ID that owns the face of an ID (itself when it is not an outfit).
function faceOwner(ids, id) { return outfitGroups(ids).baseOf.get(id) || id; }
const facesDir = root => path.join(root, scanner.META_DIR, 'faces');
function faceFile(root, state, id) {
    const rel = state.faces?.[id];
    if (!rel) return null;
    const file = path.resolve(root, rel);
    try { const stat = fs.statSync(file); return { path: file, name: path.basename(file), mtime: stat.mtimeMs }; } catch (_) { return null; }
}

// Everything the "Ảnh tham chiếu" tab shows.
function list(rootInput) {
    const { manifest, root, referenceDir, pendingDir } = project(rootInput);
    const state = readState(root);
    const { list: refs, uses, scenes, warnings, names } = catalogue(manifest);
    const approved = images(referenceDir), pending = images(pendingDir);
    const group = files => { const map = new Map(); for (const f of files) if (f.id) { if (!map.has(f.id)) map.set(f.id, []); map.get(f.id).push(f); } for (const v of map.values()) v.sort((a, b) => b.mtime - a.mtime); return map; };
    const approvedById = group(approved), pendingById = group(pending);
    const view = f => ({ path: f.path, name: f.name, relative: f.relative, mtime: f.mtime, size: f.size });
    const { baseOf, variantsOf } = outfitGroups(refs.map(r => r.id));
    const references = refs.map(ref => {
        const versions = approvedById.get(ref.id) || [], waiting = pendingById.get(ref.id) || [];
        const pinned = state.pinned[ref.id] && versions.find(v => path.resolve(v.path) === path.resolve(root, state.pinned[ref.id]));
        const active = pinned || versions[0] || null;
        const edits = state.prompts[ref.id] || [];
        const flag = state.flags[ref.id] || null;
        // replacing: a remade image waits in "Ảnh chờ duyệt" while the old one is still in use.
        // Counted as pending (not "đã có") until it is approved or dropped.
        const replacing = !!active && waiting.length > 0;
        const status = replacing ? 'pending' : flag ? 'flagged' : active ? 'ready' : waiting.length ? 'pending' : 'missing';
        return {
            id: ref.id, name: names.get(ref.id) || '', note: ref.note, sheetPrompt: ref.prompt,
            prompt: edits.length ? edits[edits.length - 1].prompt : ref.prompt,
            promptEdited: edits.length > 0, promptHistory: edits,
            scenes: uses.get(ref.id) || [], uses: (uses.get(ref.id) || []).length,
            status, replacing, active: active ? view(active) : null, pinned: !!pinned,
            versions: versions.map(view), pending: waiting.map(view),
            flag: flag ? { ...flag, label: FLAG_TYPES[flag.type] || FLAG_TYPES.other } : null,
            base: baseOf.get(ref.id) || null, variants: variantsOf.get(ref.id) || [],
            face: baseOf.has(ref.id) ? null : faceFile(root, state, ref.id)
        };
    });
    const known = new Set(refs.map(r => r.id));
    const unmatched = [...approved, ...pending].filter(f => !f.id || !known.has(f.id)).map(f => ({ ...view(f), id: f.id }));
    const counts = { total: references.length, ready: 0, pending: 0, missing: 0, flagged: 0 };
    for (const ref of references) counts[ref.status]++;
    return { root, ready: manifest.ready, referenceDir, pendingDir, references, counts, unmatched, warnings, sceneCount: scenes.length };
}

// IDs without any image, approved or pending ("Tạo các ảnh còn thiếu" only makes these).
function missing(rootInput) { return list(rootInput).references.filter(r => r.status === 'missing'); }

// The file each ID uses when a video is made (flagged images are still used until replaced).
function activeImages(rootInput) {
    const out = {};
    for (const ref of list(rootInput).references) if (ref.active) out[ref.id] = ref.active.path;
    return out;
}

function hasImage(rootInput, id) {
    const ref = list(rootInput).references.find(r => r.id === id);
    return !!ref && (ref.versions.length > 0 || ref.pending.length > 0);
}

// Move a pending image into "Ảnh tham chiếu/". If the ID is flagged, its current image goes to
// _loi/ and the flag is cleared. If the ID already has a good image, ask first (confirm) and keep
// the old one in _cu/.
function approve(rootInput, file, { confirm = false } = {}) {
    const { root, referenceDir, pendingDir } = project(rootInput);
    if (!referenceDir || !pendingDir) fail('Dự án chưa có thư mục ảnh tham chiếu / ảnh chờ duyệt.');
    if (typeof file !== 'string' || !inside(pendingDir, file) || !fs.existsSync(file)) fail('Ảnh cần duyệt phải nằm trong thư mục ảnh chờ duyệt.');
    const id = fileId(path.basename(file));
    if (!id) fail('Tên ảnh không có Reference ID (ví dụ CHAR-DANIEL-1.png).');
    const current = list(root).references.find(r => r.id === id);
    const state = readState(root);
    const flag = state.flags[id];
    let movedOld = null;
    if (current?.active) {
        if (flag) {
            movedOld = moveTo(current.active.path, path.join(referenceDir, '_loi'), `${id}__${stamp()}__${safe(flag.code || flag.type)}`);
            log(state, { action: 'to-error', id, from: current.active.path, to: movedOld, flag });
        } else {
            if (!confirm) return { success: false, needsConfirm: true, id, current: current.active };
            movedOld = moveTo(current.active.path, path.join(referenceDir, '_cu'), `${id}__${stamp()}`);
            log(state, { action: 'replace', id, from: current.active.path, to: movedOld });
        }
    }
    // Older approved copies of the same ID leave the folder too: one ID = one image in use.
    for (const old of (current?.versions || []).filter(v => !current.active || path.resolve(v.path) !== path.resolve(current.active.path))) {
        const moved = moveTo(old.path, path.join(referenceDir, '_cu'), `${id}__${stamp()}`);
        log(state, { action: 'replace', id, from: old.path, to: moved });
    }
    const target = freeName(referenceDir, id, path.extname(file).toLowerCase());
    require('./fileRetry').renameSync(file, target);
    const now = new Date(); fs.utimesSync(target, now, now); // newest version = the one in use
    delete state.flags[id]; delete state.pinned[id];
    log(state, { action: 'approve', id, from: file, to: target });
    // The other remade copies waiting for this ID are set aside in "Ảnh chờ duyệt/_bo/".
    const dropped = [];
    for (const other of (current?.pending || []).filter(p => path.resolve(p.path) !== path.resolve(file) && fs.existsSync(p.path))) {
        const moved = moveTo(other.path, path.join(pendingDir, '_bo'), path.basename(other.path, path.extname(other.path)));
        dropped.push(moved); log(state, { action: 'reject', id, from: other.path, to: moved, reason: 'another copy approved' });
    }
    writeState(root, state);
    return { success: true, id, path: target, movedOld, dropped };
}

// "Duyệt đã chọn" / "Duyệt tất cả": approve many pending images in one go (each one replaces the
// image in use, like a confirmed "Duyệt"). One ID = one image, so when several files of the same ID
// are given the first one wins and the rest are skipped (approve() sets them aside in _bo/).
// files = 'all' approves the newest pending image of every ID.
function approveMany(rootInput, files) {
    const { root } = project(rootInput);
    let wanted = files;
    if (files === 'all') wanted = list(root).references.filter(r => r.pending.length).map(r => r.pending[0].path);
    if (!Array.isArray(wanted) || !wanted.length) fail('Chưa chọn ảnh nào để duyệt.');
    const approved = [], skipped = [], errors = [], seen = new Set();
    for (const file of wanted) {
        const id = typeof file === 'string' ? fileId(path.basename(file)) : null;
        if (id && seen.has(id)) { skipped.push({ file, id, reason: 'Đã duyệt một bản khác của ID này.' }); continue; }
        try {
            const r = approve(root, file, { confirm: true });
            seen.add(r.id); approved.push(r);
        } catch (error) { errors.push({ file, id, error: error.message }); }
    }
    return { approved, skipped, errors };
}

// "Bỏ": the pending image goes to "Ảnh chờ duyệt/_bo/" (kept, never used).
function reject(rootInput, file) {
    const { root, pendingDir } = project(rootInput);
    if (!pendingDir || typeof file !== 'string' || !inside(pendingDir, file) || !fs.existsSync(file)) fail('Chỉ bỏ được ảnh trong thư mục ảnh chờ duyệt.');
    const target = moveTo(file, path.join(pendingDir, '_bo'), path.basename(file, path.extname(file)));
    const state = readState(root); log(state, { action: 'reject', id: fileId(path.basename(file)), from: file, to: target }); writeState(root, state);
    return { success: true, path: target };
}

// "Tải lên": the user's own image lands in the pending folder and is approved straight away.
function upload(rootInput, id, input, options = {}) {
    const { pendingDir } = project(rootInput);
    if (!pendingDir) fail('Dự án chưa có thư mục ảnh chờ duyệt.');
    const clean = String(id || '').trim().toUpperCase();
    if (fileId(clean) !== clean) fail('Reference ID không hợp lệ.');
    const ext = path.extname(String(input?.name || '')).toLowerCase();
    if (!IMAGE_EXT.includes(ext)) fail('Chỉ nhận ảnh .png, .jpg, .jpeg, .webp.');
    const bytes = Buffer.from(String(input?.base64 || '').replace(/^data:[^,]*,/, ''), 'base64');
    if (!bytes.length || bytes.length > MAX_UPLOAD) fail('Ảnh trống hoặc lớn hơn 25 MB.');
    const target = freeName(pendingDir, clean, ext);
    fs.writeFileSync(target, bytes);
    return { ...approve(rootInput, target, options), uploaded: target };
}

function flag(rootInput, id, info = {}) {
    const { root } = project(rootInput);
    const clean = String(id || '').trim().toUpperCase();
    if (!list(root).references.some(r => r.id === clean)) fail(`Không có Reference ID ${clean} trong dự án.`);
    const type = FLAG_TYPES[info.type] ? info.type : 'other';
    const state = readState(root);
    const previous = state.flags[clean];
    const scenes = [...new Set([...(previous?.scenes || []), ...(Array.isArray(info.scenes) ? info.scenes.map(String) : [])])];
    state.flags[clean] = {
        type, code: String(info.code || previous?.code || '').slice(0, 120), scenes,
        note: String(info.note ?? previous?.note ?? '').slice(0, 2000),
        source: ['auto', 'probe'].includes(info.source) ? info.source : 'manual', at: new Date().toISOString()
    };
    log(state, { action: 'flag', id: clean, flag: state.flags[clean] });
    writeState(root, state);
    return state.flags[clean];
}
function unflag(rootInput, id) {
    const { root } = project(rootInput);
    const state = readState(root);
    const clean = String(id || '').toUpperCase();
    if (state.flags[clean]) { log(state, { action: 'unflag', id: clean }); delete state.flags[clean]; writeState(root, state); }
    return { success: true };
}

// Edited prompts are stored with their history; the sheet is never rewritten.
function savePrompt(rootInput, id, prompt) {
    const { root } = project(rootInput);
    const clean = String(id || '').trim().toUpperCase();
    if (typeof prompt !== 'string' || !prompt.trim()) fail('Prompt không được để trống.');
    if (prompt.length > 20000) fail('Prompt quá dài (tối đa 20.000 ký tự).');
    if (!list(root).references.some(r => r.id === clean)) fail(`Không có Reference ID ${clean} trong dự án.`);
    const state = readState(root);
    state.prompts[clean] = [...(state.prompts[clean] || []), { prompt: prompt.trim(), at: new Date().toISOString() }].slice(-30);
    writeState(root, state);
    return state.prompts[clean];
}

function pin(rootInput, id, file) {
    const { root } = project(rootInput);
    const clean = String(id || '').toUpperCase();
    const ref = list(root).references.find(r => r.id === clean);
    if (!ref) fail(`Không có Reference ID ${clean} trong dự án.`);
    const state = readState(root);
    if (!file) delete state.pinned[clean];
    else {
        const version = ref.versions.find(v => path.resolve(v.path) === path.resolve(file));
        if (!version) fail('Chỉ chọn được ảnh đã duyệt của đúng ID này.');
        state.pinned[clean] = path.relative(root, version.path);
    }
    writeState(root, state);
    return { success: true };
}

// "Ảnh mặt": the user's own face picture for a character. Only a main image has one (CHAR-EZRA,
// CHAR-X-1): outfits take their face from the main image, never from this file.
function setFace(rootInput, id, input) {
    const { root } = project(rootInput);
    const clean = String(id || '').trim().toUpperCase();
    const ids = list(root).references.map(r => r.id);
    if (!ids.includes(clean)) fail(`Không có Reference ID ${clean} trong dự án.`);
    const owner = faceOwner(ids, clean);
    if (owner !== clean) fail(`${clean} là trang phục của ${owner}: chỉ ảnh chính ${owner} mới có ảnh mặt tham chiếu.`);
    const ext = path.extname(String(input?.name || '')).toLowerCase();
    if (!IMAGE_EXT.includes(ext)) fail('Ảnh mặt phải là .png, .jpg, .jpeg hoặc .webp.');
    const bytes = Buffer.from(String(input?.base64 || '').replace(/^data:[^,]*,/, ''), 'base64');
    if (!bytes.length || bytes.length > MAX_UPLOAD) fail('Ảnh mặt trống hoặc lớn hơn 25 MB.');
    const dir = facesDir(root);
    fs.mkdirSync(dir, { recursive: true });
    const target = freeName(dir, `${owner}__${stamp()}`, ext);
    fs.writeFileSync(target, bytes);
    const state = readState(root);
    state.faces = { ...(state.faces || {}), [owner]: path.relative(root, target) };
    log(state, { action: 'face', id: owner, to: target });
    writeState(root, state);
    return { success: true, id: owner, movedTo: owner !== clean ? owner : null, face: faceFile(root, state, owner) };
}
function clearFace(rootInput, id) {
    const { root } = project(rootInput);
    const clean = String(id || '').trim().toUpperCase();
    const owner = faceOwner(list(root).references.map(r => r.id), clean);
    const state = readState(root);
    if (state.faces?.[owner]) { log(state, { action: 'unface', id: owner, from: state.faces[owner] }); delete state.faces[owner]; writeState(root, state); }
    return { success: true, id: owner };
}

const OUTFIT_NOTE = 'IMPORTANT: The attached reference image shows this exact same character. Keep the face, facial features, face shape, skin tone, hair and age identical to the reference image so it is clearly the same person. Only change the outfit, pose and background as described above.';
const FACE_NOTE = 'IMPORTANT: Use the face from the attached reference image for this character: same facial features, face shape, eyes, nose, mouth and skin tone. Follow the description above for everything else.';
// Extra input for an AI reference image, read when the queue starts the job:
//   outfit (CHAR-X-2…): the APPROVED base image + keep-the-face note (a base still waiting for
//     Duyệt refuses: the app sends the outfit once the base is approved);
//   base / single ID with a chosen face: the face picture + use-this-face note.
function generationInputs(rootInput, id) {
    const listing = list(rootInput), byId = new Map(listing.references.map(r => [r.id, r]));
    const ref = byId.get(id);
    if (!ref) return { referencePaths: [], note: '' };
    if (ref.base) {
        const base = byId.get(ref.base);
        if (base?.pending.length) throw Object.assign(new Error(`BASE_PENDING_REVIEW: ${id} là trang phục của ${ref.base}; ảnh ${ref.base} đang chờ duyệt. Duyệt (hoặc Bỏ) ảnh đó trước để trang phục lấy đúng mặt.`), { code: 'BASE_PENDING_REVIEW', permanent: true });
        if (!base?.active) throw Object.assign(new Error(`BASE_IMAGE_MISSING: ${id} là trang phục của ${ref.base}, cần tạo và duyệt ảnh ${ref.base} trước để lấy mặt.`), { code: 'BASE_IMAGE_MISSING', permanent: true });
        // Sheets that already say "same person as the supplied reference" need no extra note.
        return { referencePaths: [base.active.path], note: /OUTFIT VARIANT|same (?:person|character)/i.test(ref.prompt) ? '' : OUTFIT_NOTE, base: ref.base };
    }
    if (ref.face) return { referencePaths: [ref.face.path], note: FACE_NOTE, face: true };
    return { referencePaths: [], note: '' };
}

const THUMB_WIDTH = 360;
const thumbJobs = new Map();
function thumbnail(root, file) {
    const stat = fs.statSync(file);
    const key = require('crypto').createHash('sha1').update(`${path.resolve(file)}|${stat.size}|${stat.mtimeMs}|${THUMB_WIDTH}`).digest('hex');
    const target = path.join(root, scanner.META_DIR, 'thumbs', `${key}.jpg`);
    if (fs.existsSync(target)) return Promise.resolve(target);
    if (!thumbJobs.has(key)) {
        thumbJobs.set(key, (async () => {
            fs.mkdirSync(path.dirname(target), { recursive: true });
            const temp = `${target}.${process.pid}.${Date.now()}.tmp`;
            await require('sharp')(file).rotate().resize({ width: THUMB_WIDTH, withoutEnlargement: true }).jpeg({ quality: 80 }).toFile(temp);
            require('./fileRetry').renameSync(temp, target);
            return target;
        })().finally(() => thumbJobs.delete(key)));
    }
    return thumbJobs.get(key);
}

function install(app) {
    const reply = (res, error) => res.status(error.httpStatus || 500).json({ success: false, error: error.message, ...(error.code ? { errorCode: error.code } : {}) });
    const route = (url, handler) => app.post(url, (req, res) => {
        try { const out = handler(req.body || {}); return res.set('Cache-Control', 'no-store').json({ success: true, ...out }); } catch (error) { return reply(res, error); }
    });
    route('/api/project/references', b => list(b.root));
    route('/api/project/references/approve', b => approve(b.root, b.file, { confirm: !!b.confirm }));
    route('/api/project/references/approve-many', b => approveMany(b.root, b.all ? 'all' : b.files));
    route('/api/project/references/reject', b => reject(b.root, b.file));
    route('/api/project/references/upload', b => upload(b.root, b.id, b.file, { confirm: !!b.confirm }));
    route('/api/project/references/flag', b => ({ flag: flag(b.root, b.id, { type: b.type, code: b.code, scenes: b.scenes, note: b.note, source: 'manual' }) }));
    route('/api/project/references/unflag', b => unflag(b.root, b.id));
    route('/api/project/references/prompt', b => ({ history: savePrompt(b.root, b.id, b.prompt) }));
    route('/api/project/references/pin', b => pin(b.root, b.id, b.file));
    route('/api/project/references/face', b => setFace(b.root, b.id, b.file));
    route('/api/project/references/face-clear', b => clearFace(b.root, b.id));
    // Thumbnails / previews: only image files inside the opened project.
    // thumb=1: a small JPEG (made once, kept in .vidora/thumbs) instead of the multi-MB original,
    // so the image grid stays fast; the viewer still opens the original.
    app.get('/api/project/file', async (req, res) => {
        try {
            const root = path.resolve(String(req.query.root || '')), file = path.resolve(String(req.query.file || ''));
            const ext = path.extname(file).toLowerCase();
            if (!inside(root, file) || ![...IMAGE_EXT, '.mp4'].includes(ext) || !fs.existsSync(file)) return res.status(404).end();
            if (req.query.thumb === '1' && IMAGE_EXT.includes(ext)) {
                try { return res.set('Cache-Control', 'private, max-age=31536000, immutable').type('jpeg').sendFile(await thumbnail(root, file)); }
                catch (_) { /* unreadable by sharp: fall back to the original */ }
            }
            res.set('Cache-Control', 'no-cache');
            return res.sendFile(file);
        } catch (_) { return res.status(404).end(); }
    });
}

module.exports = { bindingNames, outfitGroups, setFace, clearFace, generationInputs, list, missing, activeImages, hasImage, approve, approveMany, reject, upload, flag, unflag, savePrompt, pin, readState, images, install, FLAG_TYPES };
