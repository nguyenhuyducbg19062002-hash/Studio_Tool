// A project is one folder holding a film's script, prompt sheets, reference images and videos.
// scan() finds each part by content (sheet columns) or by name, and reports what is missing.
// Paths the user picks by hand are stored in <project>/.vidora/project.json and win over
// what the scan finds. Nothing here deletes or overwrites user files.
const fs = require('fs');
const path = require('path');
const importer = require('./promptImport');

const META_DIR = '.vidora';
const CONFIG_FILE = 'project.json';
const MAX_DEPTH = 2;
const MAX_ENTRIES = 4000;
const SHEET_EXT = /\.(xlsx|xls|csv|tsv)$/i;
const SKIP_DIRS = new Set([META_DIR, '_loi', '_cu', '_bo', 'node_modules', '.git']);
// Standard folder names created inside a project when they are missing.
const DEFAULT_DIRS = { referenceDir: 'Ảnh tham chiếu', pendingDir: 'Ảnh chờ duyệt', videosDir: 'Videos' };

// Every part of a project. kind = file | dir; required parts block "Chạy" when missing.
const ITEMS = {
    videoPrompts: { label: 'Danh sách cảnh (prompt video)', kind: 'file', required: true },
    referencePrompts: { label: 'Prompt ảnh tham chiếu', kind: 'file', required: false },
    referenceIdList: { label: 'Danh sách ID tham chiếu (txt)', kind: 'file', required: false },
    referencePromptsText: { label: 'Prompt ảnh tham chiếu (txt)', kind: 'file', required: false },
    videoPromptsText: { label: 'Prompt video (txt)', kind: 'file', required: false },
    script: { label: 'Kịch bản', kind: 'file', required: false },
    voice: { label: 'Thoại / cue nhạc', kind: 'file', required: false },
    referenceDir: { label: 'Thư mục ảnh tham chiếu', kind: 'dir', required: true },
    pendingDir: { label: 'Thư mục ảnh chờ duyệt', kind: 'dir', required: false },
    videosDir: { label: 'Thư mục video', kind: 'dir', required: false }
};

const normalize = value => String(value ?? '').normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/đ/gi, 'd').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
const fail = (message, httpStatus = 400) => { throw Object.assign(new Error(message), { httpStatus }); };

function resolveRoot(root) {
    if (typeof root !== 'string' || !root.trim()) fail('Chưa chọn thư mục dự án.');
    const full = path.resolve(root.trim());
    let stat;
    try { stat = fs.statSync(full); } catch (_) { fail(`Không mở được thư mục dự án: ${full}`); }
    if (!stat.isDirectory()) fail(`Đường dẫn dự án không phải thư mục: ${full}`);
    return full;
}

// Files and folders of the project, shallow first, then by name (stable candidate order).
function listEntries(root) {
    const files = [], dirs = [];
    const walk = (dir, depth) => {
        let entries;
        try { entries = fs.readdirSync(dir, { withFileTypes: true }); } catch (_) { return; }
        entries.sort((a, b) => a.name.localeCompare(b.name));
        for (const entry of entries) {
            if (files.length + dirs.length >= MAX_ENTRIES) return;
            if (entry.name.startsWith('~$')) continue; // Excel lock files
            const full = path.join(dir, entry.name);
            if (entry.isDirectory()) {
                if (SKIP_DIRS.has(entry.name) || entry.name.startsWith('.')) continue;
                dirs.push({ path: full, name: entry.name, depth });
                if (depth < MAX_DEPTH) walk(full, depth + 1);
            } else if (entry.isFile()) files.push({ path: full, name: entry.name, depth });
        }
    };
    walk(root, 0);
    const order = (a, b) => a.depth - b.depth || a.path.localeCompare(b.path);
    return { files: files.sort(order), dirs: dirs.sort(order) };
}

// Reads a sheet's columns: scene list (prompt + "Reference IDs") or reference list ("Reference ID" + prompt).
function inspectSheet(file) {
    try {
        const parsed = importer.parse(fs.readFileSync(file), path.basename(file));
        const scenes = parsed.sheets.find(s => s.referenceColumn);
        if (scenes) return { type: 'videoPrompts', sheet: scenes.name, count: scenes.count };
        const refs = parsed.sheets.find(s => s.referenceIdColumn);
        if (refs) return { type: 'referencePrompts', sheet: refs.name, count: refs.count };
        return { type: 'prompts', sheet: parsed.sheets[0].name, count: parsed.count };
    } catch (error) {
        return { type: null, error: error.message };
    }
}

function classifyFile(file) {
    const name = normalize(path.basename(file.name, path.extname(file.name)));
    const ext = path.extname(file.name).toLowerCase();
    if (SHEET_EXT.test(ext)) {
        const info = inspectSheet(file.path);
        if (info.type === 'videoPrompts' || info.type === 'referencePrompts') return [{ type: info.type, info }];
        if (/voice|thoai|cue|nhac/.test(name)) return [{ type: 'voice', info: {} }];
        return [];
    }
    if (ext === '.txt') {
        if (/(?:reference|ref)\s*id\s*list|id\s*list|danh sach id/.test(name)) return [{ type: 'referenceIdList', info: {} }];
        if (/(?:reference|ref|tham chieu)\s*prompt|prompt\s*(?:reference|tham chieu)/.test(name)) return [{ type: 'referencePromptsText', info: {} }];
        if (/video\s*prompt|prompt\s*video/.test(name)) return [{ type: 'videoPromptsText', info: {} }];
        return [];
    }
    if (ext === '.docx' || ext === '.doc') return [{ type: 'script', info: {}, preferred: /kich ban|script/.test(name) }];
    return [];
}

function classifyDir(dir) {
    const name = normalize(dir.name);
    if (/cho duyet|pending/.test(name)) return 'pendingDir';
    if (/tham chieu|reference/.test(name)) return 'referenceDir';
    if (/^videos?$|video/.test(name)) return 'videosDir';
    // "phim" folder at the project root: another place the user may keep the finished videos.
    if (dir.depth === 0 && /^(phim|film|films|movies?)$/.test(name)) return 'videosDir';
    return null;
}

function configPath(root) { return path.join(root, META_DIR, CONFIG_FILE); }

function readConfig(root) {
    try {
        const value = JSON.parse(fs.readFileSync(configPath(root), 'utf8'));
        return value && typeof value === 'object' ? { paths: {}, settings: {}, ...value } : { paths: {}, settings: {} };
    } catch (_) { return { paths: {}, settings: {} }; }
}

function writeConfig(root, config) {
    const file = configPath(root);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    const next = { version: 1, ...config, updatedAt: new Date().toISOString() };
    require('./fileRetry').writeAtomic(file, JSON.stringify(next, null, 2));
    return next;
}

function exists(target, kind) {
    try { const stat = fs.statSync(target); return kind === 'dir' ? stat.isDirectory() : stat.isFile(); } catch (_) { return false; }
}

// Read-only: finds every part of the project and the candidates for each.
function scan(rootInput) {
    const root = resolveRoot(rootInput);
    const config = readConfig(root);
    const { files, dirs } = listEntries(root);
    const candidates = Object.fromEntries(Object.keys(ITEMS).map(key => [key, []]));
    for (const file of files) for (const hit of classifyFile(file)) candidates[hit.type].push({ path: file.path, relative: path.relative(root, file.path), info: hit.info, preferred: !!hit.preferred });
    for (const dir of dirs) { const type = classifyDir(dir); if (type) candidates[type].push({ path: dir.path, relative: path.relative(root, dir.path), info: {} }); }
    // A "Ảnh tham chiếu" folder inside another one is not a second reference folder.
    candidates.referenceDir = candidates.referenceDir.filter(c => !candidates.referenceDir.some(o => o !== c && c.path.startsWith(o.path + path.sep)));
    candidates.script.sort((a, b) => Number(b.preferred) - Number(a.preferred));
    // "Videos" stays the default; "phim" is offered in "Lưu video vào".
    const videoNamed = c => /video/.test(normalize(path.basename(c.path))) ? 0 : 1;
    candidates.videosDir.sort((a, b) => videoNamed(a) - videoNamed(b));

    const items = {};
    for (const [key, spec] of Object.entries(ITEMS)) {
        const manual = typeof config.paths?.[key] === 'string' && config.paths[key] ? path.resolve(root, config.paths[key]) : null;
        const list = candidates[key];
        let chosen = null, source = 'missing';
        if (manual) { chosen = manual; source = exists(manual, spec.kind) ? 'manual' : 'manual-missing'; }
        else if (list.length) { chosen = list[0].path; source = 'auto'; }
        const found = source === 'auto' || source === 'manual';
        items[key] = {
            key, label: spec.label, kind: spec.kind, required: spec.required,
            path: chosen, relative: chosen ? path.relative(root, chosen) || '.' : null,
            source, found,
            info: (list.find(c => c.path === chosen) || {}).info || (found && spec.kind === 'file' && SHEET_EXT.test(chosen) ? inspectSheet(chosen) : {}),
            // More than one match and nothing chosen by hand: the UI asks which one to use.
            // (Video folder: Videos is the default and "Lưu video vào" switches, so no warning.)
            ambiguous: source === 'auto' && list.length > 1 && key !== 'videosDir',
            candidates: list.map(c => ({ path: c.path, relative: c.relative, info: c.info }))
        };
    }
    // The chosen scene sheet must really be a scene sheet.
    const scenes = items.videoPrompts;
    if (scenes.found && scenes.info && scenes.info.type && scenes.info.type !== 'videoPrompts') { scenes.found = false; scenes.source = 'invalid'; scenes.error = 'File này không có cột “Reference IDs” của danh sách cảnh.'; }
    const missingRequired = Object.values(items).filter(i => i.required && !i.found).map(i => ({ key: i.key, label: i.label, source: i.source, error: i.error }));
    return {
        root, name: path.basename(root), items, missingRequired,
        ready: missingRequired.length === 0,
        settings: config.settings || {},
        scannedAt: new Date().toISOString()
    };
}

// Opening a project creates the standard folders that are missing (never touches existing ones).
function ensureFolders(rootInput) {
    const root = resolveRoot(rootInput);
    const before = scan(root), created = [];
    for (const [key, name] of Object.entries(DEFAULT_DIRS)) {
        const item = before.items[key];
        if (item.found || item.source === 'manual-missing') continue;
        const target = path.join(root, name);
        if (!exists(target, 'dir')) { fs.mkdirSync(target, { recursive: true }); created.push(name); }
    }
    return created;
}

function setPath(rootInput, key, value) {
    const root = resolveRoot(rootInput);
    const spec = ITEMS[key];
    if (!spec) fail('Mục dự án không hợp lệ.');
    const config = readConfig(root);
    const paths = { ...(config.paths || {}) };
    if (value === null || value === undefined || value === '') delete paths[key];
    else {
        if (typeof value !== 'string') fail('Đường dẫn không hợp lệ.');
        const target = path.resolve(root, value);
        if (!exists(target, spec.kind)) fail(spec.kind === 'dir' ? `Không tìm thấy thư mục: ${target}` : `Không tìm thấy file: ${target}`);
        if (key === 'videoPrompts' && inspectSheet(target).type !== 'videoPrompts') fail('File này không phải danh sách cảnh: cần cột prompt và cột “Reference IDs”.');
        if (key === 'referencePrompts' && inspectSheet(target).type !== 'referencePrompts') fail('File này không phải danh sách ảnh tham chiếu: cần cột “Reference ID” và cột prompt.');
        // Inside the project: store relative so the project folder can be moved or copied.
        const relative = path.relative(root, target);
        paths[key] = relative && !relative.startsWith('..') && !path.isAbsolute(relative) ? relative : target;
    }
    writeConfig(root, { ...config, paths });
    return scan(root);
}

const SETTING_KEYS = { videoModel: 'string', imageModel: 'string', thinkingLevel: 'string', aspectRatio: 'string', videoThreads: 'number', imageThreads: 'number', accounts: 'array', count: 'number' };
function saveSettings(rootInput, settings) {
    const root = resolveRoot(rootInput);
    if (!settings || typeof settings !== 'object') fail('Cài đặt dự án không hợp lệ.');
    const clean = {};
    for (const [key, type] of Object.entries(SETTING_KEYS)) {
        if (!(key in settings)) continue;
        const value = settings[key];
        if (type === 'array' ? Array.isArray(value) && value.every(v => typeof v === 'string') : typeof value === type) clean[key] = value;
    }
    const config = readConfig(root);
    writeConfig(root, { ...config, settings: { ...(config.settings || {}), ...clean } });
    return { ...(config.settings || {}), ...clean };
}

// Recently opened projects, newest first, kept in the app's data folder.
class RecentProjects {
    constructor(file) { this.file = file; this.limit = 15; }
    list() {
        let items = [];
        try { items = JSON.parse(fs.readFileSync(this.file, 'utf8')); } catch (_) {}
        return (Array.isArray(items) ? items : []).filter(i => i && typeof i.path === 'string').map(i => ({ ...i, exists: exists(i.path, 'dir') }));
    }
    add(root) {
        const items = [{ path: root, name: path.basename(root), openedAt: new Date().toISOString() }, ...this.list().filter(i => path.resolve(i.path).toLowerCase() !== root.toLowerCase()).map(({ exists: _, ...i }) => i)].slice(0, this.limit);
        fs.mkdirSync(path.dirname(this.file), { recursive: true });
        require('./fileRetry').writeAtomic(this.file, JSON.stringify(items, null, 2));
        return this.list();
    }
    remove(root) {
        const items = this.list().filter(i => path.resolve(i.path).toLowerCase() !== path.resolve(root).toLowerCase()).map(({ exists: _, ...i }) => i);
        fs.mkdirSync(path.dirname(this.file), { recursive: true });
        require('./fileRetry').writeAtomic(this.file, JSON.stringify(items, null, 2));
        return this.list();
    }
}

function open(rootInput, recent) {
    const root = resolveRoot(rootInput);
    const created = ensureFolders(root);
    const manifest = scan(root);
    if (recent) recent.add(root);
    return { ...manifest, created };
}

function install(app, { getDialog, dataDir = path.join(require('./appPaths').WRITE_DIR, 'data') } = {}) {
    const recent = new RecentProjects(path.join(dataDir, 'recent-projects.json'));
    const reply = (res, error) => res.status(error.httpStatus || 500).json({ success: false, error: error.message });
    const noStore = res => res.set('Cache-Control', 'no-store');
    app.get('/api/project/recent', (req, res) => noStore(res).json({ success: true, projects: recent.list() }));
    app.post('/api/project/recent/remove', (req, res) => {
        try { return res.json({ success: true, projects: recent.remove(String(req.body?.path || '')) }); } catch (error) { return reply(res, error); }
    });
    app.post('/api/project/choose', async (req, res) => {
        const dialog = getDialog && getDialog();
        if (!dialog) return res.status(400).json({ success: false, error: 'Hãy mở app bằng CHAY_APP.bat để chọn thư mục bằng hộp thoại Windows, hoặc dán đường dẫn thư mục dự án.' });
        try {
            const selected = await dialog({ title: 'Chọn thư mục dự án', properties: ['openDirectory'] });
            if (!selected) return res.json({ success: false, canceled: true });
            return noStore(res).json({ success: true, ...open(Array.isArray(selected) ? selected[0] : selected, recent) });
        } catch (error) { return reply(res, error); }
    });
    app.post('/api/project/open', (req, res) => {
        try { return noStore(res).json({ success: true, ...open(req.body?.path, recent) }); } catch (error) { return reply(res, error); }
    });
    app.post('/api/project/scan', (req, res) => {
        try { return noStore(res).json({ success: true, ...scan(req.body?.path) }); } catch (error) { return reply(res, error); }
    });
    app.post('/api/project/set-path', (req, res) => {
        try { return noStore(res).json({ success: true, ...setPath(req.body?.root, String(req.body?.key || ''), req.body?.path) }); } catch (error) { return reply(res, error); }
    });
    // Pick one part of the project by hand with the Windows dialog.
    app.post('/api/project/choose-path', async (req, res) => {
        const dialog = getDialog && getDialog();
        const key = String(req.body?.key || ''), spec = ITEMS[key];
        if (!spec) return res.status(400).json({ success: false, error: 'Mục dự án không hợp lệ.' });
        if (!dialog) return res.status(400).json({ success: false, error: 'Hãy mở app bằng CHAY_APP.bat để chọn bằng hộp thoại Windows.' });
        try {
            const root = resolveRoot(req.body?.root);
            const filters = spec.kind === 'dir' ? undefined
                : key === 'script' ? [{ name: 'Word', extensions: ['docx', 'doc'] }]
                : /Text$|IdList$/.test(key) ? [{ name: 'Text', extensions: ['txt'] }]
                : [{ name: 'Excel / CSV', extensions: ['xlsx', 'xls', 'csv', 'tsv'] }];
            const selected = await dialog({ title: `Chọn ${spec.label.toLowerCase()}`, defaultPath: root, properties: [spec.kind === 'dir' ? 'openDirectory' : 'openFile'], ...(filters ? { filters } : {}) });
            if (!selected) return res.json({ success: false, canceled: true });
            return noStore(res).json({ success: true, ...setPath(root, key, Array.isArray(selected) ? selected[0] : selected) });
        } catch (error) { return reply(res, error); }
    });
    app.post('/api/project/settings', (req, res) => {
        try { return res.json({ success: true, settings: saveSettings(req.body?.root, req.body?.settings) }); } catch (error) { return reply(res, error); }
    });
    return { recent };
}

module.exports = { scan, open, ensureFolders, setPath, saveSettings, readConfig, RecentProjects, install, ITEMS, DEFAULT_DIRS, META_DIR };
