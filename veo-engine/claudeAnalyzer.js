// E3 – "Phân tích bằng Claude": why did a scene fail, and should the prompt or the app change?
// Two ways to reach Claude, chosen automatically (no extra login inside the app):
//   cli – Claude Code already installed and signed in on this machine (`claude -p`)
//   api – an Anthropic API key pasted in the app settings (official @anthropic-ai/sdk)
// Claude gets the failed scene(s) (prompt as sent, images sent, Google's answer, upload stage,
// app checks), successful scenes that share characters (prompt + frames from their videos),
// the reference prompts of the suspect images and the E2 suspect list. It answers with a fixed
// JSON shape. Suggestions are only stored and shown; nothing is changed automatically.
const fs = require('fs');
const path = require('path');
const { spawn, execFile } = require('child_process');
const scanner = require('./projectScanner');

const DEFAULT_MODEL = 'claude-opus-5-5';
let SETTINGS_FILE = path.join(require('./appPaths').WRITE_DIR, 'data', 'claude-settings.json');
const MAX_IMAGES = 12, MAX_SUCCESS_SCENES = 4, MAX_FAILED_SCENES = 8;
const CLI_TIMEOUT = 8 * 60 * 1000;
const jobs = new Map();
let transport = null; // tests replace the CLI / API callers
let cliCache = null;

const RESULT_SCHEMA = {
    type: 'object', additionalProperties: false,
    required: ['cause', 'confidence', 'summary', 'suspects', 'fix', 'evidence'],
    properties: {
        cause: { type: 'string', enum: ['reference_image', 'video_prompt', 'combination', 'app', 'unknown'] },
        confidence: { type: 'string', enum: ['high', 'medium', 'low'] },
        summary: { type: 'string' },
        suspects: { type: 'array', items: { type: 'object', additionalProperties: false, required: ['id', 'reason'], properties: { id: { type: 'string' }, reason: { type: 'string' } } } },
        fix: {
            type: 'object', additionalProperties: false, required: ['type', 'referencePrompts', 'videoPrompts', 'appIssue'],
            properties: {
                type: { type: 'string', enum: ['reference_prompt', 'video_prompt', 'app', 'none'] },
                referencePrompts: { type: 'array', items: { type: 'object', additionalProperties: false, required: ['id', 'prompt', 'change'], properties: { id: { type: 'string' }, prompt: { type: 'string' }, change: { type: 'string' } } } },
                videoPrompts: { type: 'array', items: { type: 'object', additionalProperties: false, required: ['key', 'prompt', 'change'], properties: { key: { type: 'string' }, prompt: { type: 'string' }, change: { type: 'string' } } } },
                appIssue: { type: 'string' }
            }
        },
        evidence: { type: 'array', items: { type: 'string' } }
    }
};

// ---------- settings ----------
function readSettings(file = SETTINGS_FILE) {
    try { return { mode: 'auto', apiKey: '', model: '', cliPath: '', ...JSON.parse(fs.readFileSync(file, 'utf8')) }; } catch (_) { return { mode: 'auto', apiKey: '', model: '', cliPath: '' }; }
}
function saveSettings(input, file = SETTINGS_FILE) {
    const current = readSettings(file);
    const next = { ...current };
    if (input.mode !== undefined) { if (!['auto', 'cli', 'api'].includes(input.mode)) throw Object.assign(new Error('Cách gọi Claude không hợp lệ.'), { httpStatus: 400 }); next.mode = input.mode; }
    if (input.apiKey !== undefined) { const key = String(input.apiKey).trim(); if (key && !/^sk-ant-[A-Za-z0-9_-]{20,}$/.test(key)) throw Object.assign(new Error('API key Claude phải bắt đầu bằng sk-ant-.'), { httpStatus: 400 }); next.apiKey = key; }
    if (input.model !== undefined) { const model = String(input.model).trim(); if (model && !/^[a-z0-9.-]{3,60}$/.test(model)) throw Object.assign(new Error('Tên model không hợp lệ.'), { httpStatus: 400 }); next.model = model; }
    if (input.cliPath !== undefined) next.cliPath = String(input.cliPath).trim();
    fs.mkdirSync(path.dirname(file), { recursive: true });
    require('./fileRetry').writeAtomic(file, JSON.stringify(next, null, 2));
    cliCache = null;
    return next;
}
const maskKey = key => key ? `${key.slice(0, 10)}…${key.slice(-4)}` : '';

// ---------- detection ----------
function run(cmd, args, { input, cwd, timeout = 20000 } = {}) {
    return new Promise((resolve, reject) => {
        const win = process.platform === 'win32';
        // .cmd launchers need the shell on Windows; args are fixed tokens (model name is validated).
        const shell = win && (/\.(cmd|bat)$/i.test(cmd) || !/[\\/]/.test(cmd));
        const child = spawn(shell && /\s/.test(cmd) ? `"${cmd}"` : cmd, args, { cwd, shell, windowsHide: true, env: { ...process.env } });
        let out = '', err = '', done = false;
        const timer = setTimeout(() => { if (!done) { done = true; try { child.kill(); } catch (_) {} reject(Object.assign(new Error('Claude không trả lời trong thời gian cho phép.'), { code: 'CLAUDE_TIMEOUT' })); } }, timeout);
        child.stdout.on('data', d => { out += d; });
        child.stderr.on('data', d => { err += d; });
        child.on('error', e => { if (!done) { done = true; clearTimeout(timer); reject(e); } });
        child.on('close', code => { if (!done) { done = true; clearTimeout(timer); resolve({ code, out, err }); } });
        if (input !== undefined) child.stdin.end(input); else child.stdin.end();
    });
}
function cliCandidates(settings) {
    const list = [];
    if (settings.cliPath) list.push(settings.cliPath);
    if (process.platform === 'win32') {
        if (process.env.APPDATA) list.push(path.join(process.env.APPDATA, 'npm', 'claude.cmd'));
        if (process.env.USERPROFILE) list.push(path.join(process.env.USERPROFILE, '.local', 'bin', 'claude.exe'));
        if (process.env.LOCALAPPDATA) list.push(path.join(process.env.LOCALAPPDATA, 'Programs', 'claude', 'claude.exe'));
    } else {
        // An app opened from Finder / the Dock does not get the shell PATH, so look where the
        // installers put claude (native installer, Homebrew, npm global).
        const home = process.env.HOME || require('os').homedir();
        list.push(path.join(home, '.local', 'bin', 'claude'), path.join(home, '.claude', 'local', 'claude'),
            '/opt/homebrew/bin/claude', '/usr/local/bin/claude', path.join(home, '.npm-global', 'bin', 'claude'));
    }
    list.push('claude');
    return [...new Set(list)].filter(c => c === 'claude' || fs.existsSync(c));
}
async function detectCli(settings = readSettings()) {
    if (cliCache && Date.now() - cliCache.at < 60000) return cliCache.value;
    let value = { available: false };
    for (const cmd of cliCandidates(settings)) {
        try {
            const r = await run(cmd, ['--version'], { timeout: 15000 });
            const version = (r.out || '').trim().split(/\r?\n/)[0];
            if (r.code === 0 && /\d+\.\d+/.test(version)) { value = { available: true, path: cmd, version }; break; }
        } catch (_) {}
    }
    cliCache = { at: Date.now(), value };
    return value;
}
async function status() {
    const settings = readSettings();
    const cli = transport?.status ? await transport.status() : await detectCli(settings);
    const api = { available: !!settings.apiKey, key: maskKey(settings.apiKey) };
    let active = null;
    if (settings.mode === 'cli') active = cli.available ? 'cli' : null;
    else if (settings.mode === 'api') active = api.available ? 'api' : null;
    else active = cli.available ? 'cli' : api.available ? 'api' : null;
    return { mode: settings.mode, active, cli, api, model: settings.model || (active === 'api' ? DEFAULT_MODEL : ''), defaultModel: DEFAULT_MODEL };
}

// ---------- calling Claude ----------
function extractJson(text) {
    const cleaned = String(text || '').replace(/^```(?:json)?\s*/m, '').replace(/```\s*$/m, '');
    const start = cleaned.indexOf('{'), end = cleaned.lastIndexOf('}');
    if (start < 0 || end <= start) throw Object.assign(new Error('Claude không trả về JSON đúng mẫu.'), { code: 'CLAUDE_BAD_OUTPUT', raw: String(text).slice(0, 4000) });
    return JSON.parse(cleaned.slice(start, end + 1));
}

async function callCli({ prompt, images, workDir, model }, cli) {
    const list = images.map((img, i) => `${i + 1}. ${img.file} – ${img.label}`).join('\n');
    const full = `${prompt}\n\n## Ảnh trong thư mục làm việc (dùng công cụ Read để xem từng ảnh)\n${list || '(không có ảnh)'}\n\n## Định dạng trả lời\nChỉ trả về MỘT đối tượng JSON hợp lệ (không markdown, không giải thích ngoài JSON) theo JSON Schema sau:\n${JSON.stringify(RESULT_SCHEMA)}`;
    const args = ['-p', '--output-format', 'json', '--tools', 'Read', '--allowedTools', 'Read', ...(model ? ['--model', model] : [])];
    const r = await run(cli.path, args, { input: full, cwd: workDir, timeout: CLI_TIMEOUT });
    let envelope;
    try { envelope = JSON.parse(r.out); } catch (_) { throw Object.assign(new Error(`Claude trên máy báo lỗi: ${(r.err || r.out || '').trim().slice(0, 400) || `mã thoát ${r.code}`}`), { code: 'CLAUDE_CLI_ERROR' }); }
    if (envelope.is_error) throw Object.assign(new Error(`Claude trên máy báo lỗi: ${String(envelope.result || '').slice(0, 400)}. Nếu chưa đăng nhập, mở terminal và chạy “claude” để đăng nhập.`), { code: 'CLAUDE_CLI_ERROR' });
    return { result: envelope.structured_output || extractJson(envelope.result), model: envelope.model || model || 'claude-code', usage: envelope.usage || null };
}

async function callApi({ prompt, images, model }, apiKey) {
    const Anthropic = require('@anthropic-ai/sdk').default || require('@anthropic-ai/sdk');
    const sharp = require('sharp');
    const client = new Anthropic({ apiKey, timeout: 10 * 60 * 1000 });
    const content = [];
    for (const img of images) {
        const data = (await sharp(img.path).resize({ width: 1024, height: 1024, fit: 'inside', withoutEnlargement: true }).jpeg({ quality: 85 }).toBuffer()).toString('base64');
        content.push({ type: 'text', text: `Ảnh: ${img.label}` });
        content.push({ type: 'image', source: { type: 'base64', media_type: 'image/jpeg', data } });
    }
    content.push({ type: 'text', text: prompt });
    const response = await client.beta.messages.create({
        model, max_tokens: 16000,
        betas: ['server-side-fallback-2026-07-01'], fallbacks: 'default',
        output_config: { effort: 'high', format: { type: 'json_schema', schema: RESULT_SCHEMA } },
        messages: [{ role: 'user', content }]
    });
    if (response.stop_reason === 'refusal') throw Object.assign(new Error(`Claude từ chối phân tích (${response.stop_details?.category || 'không rõ lý do'}).`), { code: 'CLAUDE_REFUSAL' });
    if (response.stop_reason === 'max_tokens') throw Object.assign(new Error('Câu trả lời của Claude bị cắt (quá dài).'), { code: 'CLAUDE_TRUNCATED' });
    const text = response.content.filter(b => b.type === 'text').map(b => b.text).join('');
    return { result: extractJson(text), model: response.model, usage: response.usage || null };
}

function explainApiError(error) {
    let Anthropic; try { Anthropic = require('@anthropic-ai/sdk').default || require('@anthropic-ai/sdk'); } catch (_) {}
    if (Anthropic && error instanceof Anthropic.AuthenticationError) return 'API key Claude không đúng hoặc đã bị thu hồi.';
    if (Anthropic && error instanceof Anthropic.PermissionDeniedError) return 'API key không có quyền dùng model này.';
    if (Anthropic && error instanceof Anthropic.RateLimitError) return 'Claude đang giới hạn tốc độ (429). Thử lại sau ít phút.';
    if (Anthropic && error instanceof Anthropic.BadRequestError) return `Claude từ chối yêu cầu: ${error.message}`;
    if (Anthropic && error instanceof Anthropic.APIConnectionError) return 'Không kết nối được tới Claude API. Kiểm tra mạng / proxy.';
    if (Anthropic && error instanceof Anthropic.APIError) return `Claude API lỗi ${error.status}: ${error.message}`;
    return error.message;
}

// ---------- building the question ----------
function extractFrames(video, dir, base) {
    let ffmpeg; try { ffmpeg = require('ffmpeg-static'); } catch (_) { return Promise.resolve([]); }
    const shots = [['a', ['-ss', '1']], ['b', ['-sseof', '-1.2']]];
    return Promise.all(shots.map(([tag, seek]) => new Promise(resolve => {
        const out = path.join(dir, `${base}_${tag}.jpg`);
        execFile(ffmpeg, ['-y', ...seek, '-i', video, '-frames:v', '1', '-vf', 'scale=640:-2', out], { timeout: 30000, windowsHide: true }, () => resolve(fs.existsSync(out) ? out : null));
    }))).then(list => list.filter(Boolean));
}

async function buildContext(rootInput, target) {
    const scenesMod = require('./projectScenes'), refsMod = require('./projectReferences'), errors = require('./projectErrors');
    const scenes = scenesMod.list(rootInput), root = scenes.root;
    const refs = refsMod.list(root), suspects = errors.analyze(root);
    const byKey = new Map(scenes.scenes.map(s => [s.key, s])), refById = new Map(refs.references.map(r => [r.id, r]));
    const failedAll = scenes.scenes.filter(s => s.lastAttempt?.status === 'error' && !s.videos.length);
    let failed;
    if (target.type === 'scene') failed = [byKey.get(String(target.key))].filter(s => s && s.lastAttempt?.status === 'error');
    else if (target.type === 'reference') { const flag = refById.get(target.id)?.flag; failed = failedAll.filter(s => s.refs.includes(target.id) || flag?.scenes?.includes(s.key)); }
    else failed = failedAll;
    failed = failed.slice(0, MAX_FAILED_SCENES);
    if (!failed.length) throw Object.assign(new Error('Chưa có cảnh lỗi nào để phân tích.'), { httpStatus: 400 });
    // Compare with successful scenes that share any image with the failed ones; the target image
    // (if any) is shown first.
    const focusIds = new Set([...(target.type === 'reference' ? [target.id] : []), ...failed.flatMap(s => s.refs)]);
    const success = scenes.scenes.filter(s => s.videos.length && s.refs.some(id => focusIds.has(id)))
        .sort((a, b) => b.refs.filter(id => focusIds.has(id)).length - a.refs.filter(id => focusIds.has(id)).length).slice(0, MAX_SUCCESS_SCENES);
    const workDir = path.join(root, scanner.META_DIR, 'analysis', 'work', `${Date.now()}`);
    fs.mkdirSync(workDir, { recursive: true });
    const images = [];
    const suspectIds = new Set(suspects.suspects.map(s => s.id));
    const rank = id => (id === target.id ? 2 : 0) + (suspectIds.has(id) ? 1 : 0);
    const imageIds = [...focusIds].sort((a, b) => rank(b) - rank(a));
    for (const id of imageIds) {
        if (images.length >= MAX_IMAGES - 2) break;
        const ref = refById.get(id); if (!ref?.active) continue;
        const file = `ref_${id}${path.extname(ref.active.path)}`;
        fs.copyFileSync(ref.active.path, path.join(workDir, file));
        images.push({ file, path: path.join(workDir, file), label: `ảnh tham chiếu ${id}${suspectIds.has(id) ? ' (nghi vấn)' : ''}${ref.flag ? ` (đang đánh dấu: ${ref.flag.label})` : ''}` });
    }
    for (const scene of success) {
        if (images.length >= MAX_IMAGES) break;
        for (const frame of await extractFrames(scene.videos[0].path, workDir, `frame_${scene.key}`)) {
            if (images.length >= MAX_IMAGES) break;
            images.push({ file: path.basename(frame), path: frame, label: `khung hình từ video đã làm được của cảnh ${scene.key}` });
        }
    }
    const lastRequest = key => errors.listRequests(root, key).slice(-1)[0] || null;
    const data = {
        project: scenes.name,
        target,
        failedScenes: failed.map(s => { const r = lastRequest(s.key); return { key: s.key, summary: s.summary, refs: s.refs, promptSent: r?.prompt || s.prompt, error: s.lastAttempt, stage: r?.stage || null, uploads: r?.uploads || [], imagesSent: r?.sent || [], appChecks: r?.appChecks || [], model: r?.model || null, duration: r?.duration || null }; }),
        successfulScenes: success.map(s => ({ key: s.key, summary: s.summary, refs: s.refs, prompt: s.prompt })),
        referencePrompts: [...focusIds].map(id => refById.get(id)).filter(Boolean).map(r => ({ id: r.id, note: r.note, prompt: r.prompt, flag: r.flag })),
        automaticSuspects: suspects.suspects.filter(s => focusIds.has(s.id))
    };
    const prompt = `Bạn là chuyên gia xử lý lỗi tạo video AI (Google Flow: Veo / Omi) cho một xưởng làm phim ngắn.
Google đã chặn các cảnh dưới đây. Hãy tìm nguyên nhân và cách sửa.

Bối cảnh:
- Mỗi cảnh gửi kèm các ảnh tham chiếu theo Reference ID (CHAR-* = nhân vật, LOC-* = bối cảnh, PROP-* = đạo cụ).
- PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED nghĩa là Google cho rằng khuôn mặt giống người nổi tiếng; thường do ẢNH THAM CHIẾU nhân vật, đôi khi do tên người thật trong prompt.
- PUBLIC_ERROR_IP_INPUT_IMAGE nghĩa là ảnh đầu vào bị từ chối (bản quyền / người nổi tiếng / logo).
- Ảnh đã từng đi qua trong cảnh thành công thường là ảnh sạch. "automaticSuspects" là kết quả khoanh vùng tự động của app.
- "appChecks", "uploads", "imagesSent", "stage" giúp nhận ra lỗi do APP gửi sai (thiếu ảnh, gửi nhầm ảnh, prompt gọi @ID không được gửi, quá số ảnh, lỗi ở bước upload…). Chỉ kết luận "app" khi có bằng chứng như vậy.
- So sánh ảnh tham chiếu nghi vấn với khung hình của các cảnh đã làm được.

Yêu cầu:
- Trả lời bằng tiếng Việt (summary, reason, change, evidence, appIssue).
- Prompt gợi ý giữ ngôn ngữ của prompt gốc (thường là tiếng Anh) và giữ nguyên cấu trúc; chỉ đổi phần cần đổi. Với ảnh nhân vật nghi giống người nổi tiếng: giữ vai trò / tuổi / trang phục, làm khuôn mặt đời thường và khác biệt hơn (tỉ lệ khuôn mặt, mũi, lông mày, nốt ruồi, tàn nhang, tóc), bỏ kiểu ảnh tạp chí.
- Nếu không đủ căn cứ thì cause = "unknown" và confidence = "low".

Dữ liệu (JSON):
${JSON.stringify(data, null, 1)}`;
    return { root, prompt, images, workDir, data };
}

// ---------- jobs ----------
const analysisDir = root => path.join(root, scanner.META_DIR, 'analysis');
function listAnalyses(rootInput) {
    const root = scanner.scan(rootInput).root, dir = analysisDir(root);
    let names = []; try { names = fs.readdirSync(dir).filter(n => n.endsWith('.json')); } catch (_) {}
    return names.sort().reverse().map(n => { try { return { file: n, ...JSON.parse(fs.readFileSync(path.join(dir, n), 'utf8')) }; } catch (_) { return null; } }).filter(Boolean);
}

async function analyze(rootInput, target) {
    const st = await status();
    if (!st.active) throw Object.assign(new Error('Chưa kết nối được Claude: cài và đăng nhập Claude Code trên máy, hoặc dán API key Claude trong mục Claude.'), { httpStatus: 400, code: 'CLAUDE_UNAVAILABLE' });
    const settings = readSettings();
    const context = await buildContext(rootInput, target);
    const model = settings.model || (st.active === 'api' ? DEFAULT_MODEL : '');
    let answer;
    try {
        if (transport?.call) answer = await transport.call(st.active, { ...context, model });
        else if (st.active === 'cli') answer = await callCli({ ...context, model }, st.cli);
        else answer = await callApi({ ...context, model }, settings.apiKey);
    } catch (error) {
        throw Object.assign(new Error(st.active === 'api' ? explainApiError(error) : error.message), { code: error.code || 'CLAUDE_ERROR' });
    } finally {
        try { fs.rmSync(context.workDir, { recursive: true, force: true }); } catch (_) {}
    }
    const record = {
        target: { ...target, scenes: context.data.failedScenes.map(s => s.key) }, mode: st.active, model: answer.model || model || null,
        createdAt: new Date().toISOString(), result: answer.result, usage: answer.usage || null,
        inputs: { failedScenes: context.data.failedScenes.map(s => s.key), successfulScenes: context.data.successfulScenes.map(s => s.key), images: context.images.map(i => i.label) }
    };
    const dir = analysisDir(context.root); fs.mkdirSync(dir, { recursive: true });
    const name = `${new Date().toISOString().replace(/[-:]/g, '').replace('T', '-').slice(0, 15)}__${target.type}${target.key ? '-' + target.key : target.id ? '-' + target.id : ''}.json`;
    require('./fileRetry').writeAtomic(path.join(dir, name), JSON.stringify(record, null, 2));
    return { file: name, ...record };
}

function start(rootInput, target) {
    if (!target || !['scene', 'reference', 'project'].includes(target.type)) throw Object.assign(new Error('Đối tượng phân tích không hợp lệ.'), { httpStatus: 400 });
    const id = `an-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
    const job = { id, status: 'running', startedAt: Date.now(), target };
    jobs.set(id, job);
    analyze(rootInput, target).then(result => { job.status = 'done'; job.result = result; }, error => { job.status = 'failed'; job.error = error.message; job.code = error.code; });
    return job;
}

function install(app) {
    const reply = (res, error) => res.status(error.httpStatus || 500).json({ success: false, error: error.message, errorCode: error.code });
    app.get('/api/claude/status', async (req, res) => { try { res.set('Cache-Control', 'no-store').json({ success: true, ...(await status()) }); } catch (e) { reply(res, e); } });
    app.post('/api/claude/settings', async (req, res) => { try { saveSettings(req.body || {}); res.json({ success: true, ...(await status()) }); } catch (e) { reply(res, e); } });
    app.post('/api/project/analyze', (req, res) => { try { const job = start(req.body?.root, req.body?.target); res.json({ success: true, jobId: job.id, status: job.status }); } catch (e) { reply(res, e); } });
    app.get('/api/project/analyze/:id', (req, res) => {
        const job = jobs.get(req.params.id);
        if (!job) return res.status(404).json({ success: false, error: 'Không tìm thấy lượt phân tích.' });
        res.set('Cache-Control', 'no-store').json({ success: true, id: job.id, status: job.status, result: job.result, error: job.error, errorCode: job.code });
    });
    app.post('/api/project/analyses', (req, res) => { try { res.json({ success: true, analyses: listAnalyses(req.body?.root) }); } catch (e) { reply(res, e); } });
}

module.exports = { status, readSettings, saveSettings, detectCli, analyze, start, listAnalyses, buildContext, extractJson, RESULT_SCHEMA, install, DEFAULT_MODEL, _setTransport: t => { transport = t; cliCache = null; }, _setSettingsFile: f => { SETTINGS_FILE = f; cliCache = null; } };
