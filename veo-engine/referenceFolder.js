// Reference images live in a folder the user picks; each file is named after its
// Reference ID (CHAR-TESSA-1.png, LOC-27.jpg). Segments are only submitted when
// every ID in their "Reference IDs" cell resolves to a file in that folder.
const fs = require('fs');
const path = require('path');
const MAX_IMAGE_BYTES = 25 * 1024 * 1024;
const EXTENSIONS = ['.png', '.jpg', '.jpeg', '.webp']; // earlier wins when one ID has several files
const MAX_DEPTH = 3, MAX_FILES = 5000;
const normalizeId = value => String(value ?? '').trim().replace(/^@/, '').toUpperCase();
// The ID is the leading PREFIX-PART(-PART...) of the file name; anything after "_", " ", "(" or "."
// is ignored, so "LOC-10_19cbd94e.jpg" and "CHAR-TESSA-1 (2).png" map to LOC-10 / CHAR-TESSA-1.
// Names without such an ID ("Clubhouse_entry_reference_sheet.jpg") are reported, not guessed.
function fileId(name) {
    const match = /^[A-Z][A-Z0-9]*(?:-[A-Z0-9]+)+?(?=$|[_ (.])/.exec(normalizeId(path.basename(name, path.extname(name))));
    return match ? match[0] : null;
}
// The newest file of an ID wins (a re-made image replaces the old one without renaming it).
// Same time: a file named exactly "<ID>.ext" over a suffixed one, then png > jpg > webp.
const rank = (id, name) => [path.basename(name, path.extname(name)).toUpperCase() === id ? 0 : 1, EXTENSIONS.indexOf(path.extname(name).toLowerCase())];
const better = (id, a, b) => { if (a.mtime !== b.mtime) return b.mtime - a.mtime; const [x, y] = [rank(id, a.path), rank(id, b.path)]; return x[0] - y[0] || x[1] - y[1]; };
// Folders the app keeps aside (_loi = errors, _cu = replaced, _bo = rejected) are never used.
const skipDir = name => name.startsWith('_') || name.startsWith('.');
function listImages(root) {
    const files = [];
    const walk = (dir, depth) => {
        let entries;
        try { entries = fs.readdirSync(dir, { withFileTypes: true }); } catch (error) { if (depth === 0) throw error; return; }
        for (const entry of entries.sort((a, b) => a.name.localeCompare(b.name))) {
            const full = path.join(dir, entry.name);
            if (entry.isDirectory()) { if (depth < MAX_DEPTH && !skipDir(entry.name)) walk(full, depth + 1); }
            else if (entry.isFile() && EXTENSIONS.includes(path.extname(entry.name).toLowerCase()) && files.length < MAX_FILES) files.push(full);
        }
    };
    walk(root, 0);
    return files;
}
function scan(folder) {
    if (typeof folder !== 'string' || !folder.trim()) throw Object.assign(new Error('Chưa chọn thư mục ảnh tham chiếu.'), { httpStatus: 400 });
    const root = path.resolve(folder.trim());
    let files;
    try { files = listImages(root); } catch (_) { throw Object.assign(new Error(`Không mở được thư mục ảnh tham chiếu: ${root}`), { httpStatus: 400 }); }
    const images = {}, duplicates = [], tooLarge = [], unrecognized = [];
    for (const file of files) {
        const relative = path.relative(root, file), id = fileId(file);
        if (!id) { unrecognized.push(relative); continue; }
        const { size, mtimeMs: mtime } = fs.statSync(file);
        if (size > MAX_IMAGE_BYTES) { tooLarge.push(relative); continue; }
        const current = images[id], candidate = { name: relative, path: file, size, mtime };
        if (current) { duplicates.push(id); if (better(id, current, candidate) <= 0) continue; }
        images[id] = candidate;
    }
    return { path: root, images, count: Object.keys(images).length, duplicates: [...new Set(duplicates)], tooLarge, unrecognized };
}
// Split segments into ready (all images found) and missing (listing absent IDs).
function check(folderScan, references) {
    return references.map((ids, index) => {
        const wanted = (ids || []).map(normalizeId).filter(Boolean);
        return { index, ids: wanted, missing: wanted.filter(id => !folderScan.images[id]) };
    });
}
function install(app, { getDialog }) {
    const reply = (res, error) => res.status(error.httpStatus || 500).json({ success: false, error: error.message });
    app.post('/api/studio/reference-folder/choose', async (req, res) => {
        const dialog = getDialog();
        if (!dialog) return res.status(400).json({ success: false, error: 'Hãy mở CHAY_APP.bat để chọn thư mục bằng hộp thoại Windows, hoặc dán đường dẫn thư mục.' });
        try {
            const selected = await dialog({ title: 'Chọn thư mục ảnh tham chiếu', defaultPath: typeof req.body?.path === 'string' && req.body.path ? req.body.path : undefined, properties: ['openDirectory'] });
            if (!selected) return res.json({ success: false, canceled: true });
            return res.json({ success: true, ...scan(Array.isArray(selected) ? selected[0] : selected) });
        } catch (error) { return reply(res, error); }
    });
    app.post('/api/studio/reference-folder/scan', (req, res) => {
        try { return res.set('Cache-Control', 'no-store').json({ success: true, ...scan(req.body?.path) }); } catch (error) { return reply(res, error); }
    });
}
module.exports = { scan, check, normalizeId, fileId, install, MAX_IMAGE_BYTES };
