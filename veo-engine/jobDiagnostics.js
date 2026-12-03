const { AsyncLocalStorage } = require('async_hooks');
const { randomUUID } = require('crypto');
const context = new AsyncLocalStorage(), requests = new AsyncLocalStorage();
const jobs = new Map();
const completedIds = [];
const totals = { queued: 0, running: 0, succeeded: 0, failed: 0, cancelled: 0 };
const clean = value => require('./adminDebug').redact(value);
function params(data = {}) {
    const out = {};
    for (const k of ['prompt', 'mode', 'videoModel', 'imageModel', 'aspectRatio', 'resolution', 'count', 'videoDuration', 'relaxed', 'seed', 'stt']) {
        const value = data[k];
        if (['string', 'number', 'boolean'].includes(typeof value)) out[k] = typeof value === 'string' ? clean(value).slice(0, k === 'prompt' ? 2000 : 200) : value;
    }
    out.referenceImages = Array.isArray(data.images) ? data.images.length : Array.isArray(data.image_paths) ? data.image_paths.length : data.image || data.image_path ? 1 : 0;
    out.hasVideo = !!(data.video || data.videoMediaId || data.video_path);
    return out;
}
function middleware(req, res, next) {
    if (req.method !== 'POST') return next();
    return requests.run({ endpoint: clean(typeof req.body?.endpoint === 'string' ? req.body.endpoint : req.path).slice(0, 200), params: params(req.body?.data || req.body || {}) }, next);
}
function create(kind, options) {
    const id = options.jobId || randomUUID(), request = requests.getStore() || {};
    jobs.set(id, { id, kind, status: 'queued', createdAt: Date.now(), receivedAtMs: options.receivedAtMs,
        endpoint: request.endpoint || kind, params: request.params || {}, accounts: (options.accounts || []).slice(0, 1000), timeline: [], logs: [], captcha: [] });
    totals.queued++; return id;
}
function trim() {
    while (completedIds.length > 500) jobs.delete(completedIds.shift());
}
function noteFor(id, stage, data = {}) {
    const job = jobs.get(id); if (!job) return;
    const entry = { at: Date.now(), stage, ...data };
    job.timeline.push(entry); if (job.timeline.length > 50) job.timeline.shift();
    if (stage === 'captcha-browser' || stage === 'captcha-service') { job.captcha.push(entry); if (job.captcha.length > 30) job.captcha.shift(); }
}
function note(stage, data) { noteFor(context.getStore(), stage, data); require('./jobProgress').report(stage, data); }
function log(message) {
    const job = jobs.get(context.getStore()); if (!job) return;
    job.logs.push({ at: Date.now(), text: clean(message).slice(0, 1500) }); if (job.logs.length > 40) job.logs.shift();
}
function start(id, account) {
    const j = jobs.get(id); if (!j) return;
    totals[j.status]--; j.status = 'running'; totals.running++; j.startedAt = Date.now(); j.account = account;
    noteFor(id, 'running', { account });
}
function category(text) {
    if (/CREDIT_LOCKED/.test(text)) return 'credit-locked';
    if (/STOPPED_BY_USER/.test(text)) return 'cancelled';
    if (/FLOW_RPC_E_\d+/.test(text)) return 'flow-rpc';
    if (/captcha|recaptcha/i.test(text)) return 'captcha';
    const kind = require('./flowError').kind(text);
    if (kind === 'input-image-policy') return 'input-image-policy';
    if (kind === 'busy') return 'rate-limit';
    if (kind === 'quota' || kind === 'daily-quota') return 'quota';
    if (kind === 'authentication') return 'authentication';
    if (/timeout|timed.?out|ETIMEDOUT/i.test(text)) return 'timeout';
    return 'other';
}
function finish(id, result, error) {
    const j = jobs.get(id); if (!j || j.finishedAt) return;
    const failure = error || (result?.success === false ? result : null);
    const message = failure ? clean(failure.message || failure.error || String(failure)).slice(0, 4000) : '';
    totals[j.status]--; j.status = failure ? category(message) === 'cancelled' ? 'cancelled' : 'failed' : 'succeeded'; totals[j.status]++;
    j.finishedAt = Date.now(); j.error = message || null; j.errorCategory = failure ? category(message) : null;
    j.errorCode = safeObject(failure?.code || failure?.errorCode || null);
    j.result = failure ? null : { success: true, mediaCount: Array.isArray(result?.media) ? result.media.length : null };
    const response = error ? require('./googleErrorDetails').details(error) : failure?.googleResponse;
    if (response) j.response = safeObject(response);
    noteFor(id, j.status, { error: j.error }); completedIds.push(id); trim();
}
function safeObject(value) {
    let remaining = 12000;
    function visit(v, depth = 0) {
        if (remaining <= 0 || depth > 5) return '[truncated]';
        if (typeof v === 'string') { const s = clean(v).slice(0, Math.min(remaining, 3000)); remaining -= s.length; return s; }
        if (Array.isArray(v)) return v.slice(0, 15).map(x => visit(x, depth + 1));
        if (v && typeof v === 'object') return Object.fromEntries(Object.entries(v).slice(0, 30).map(([k, x]) => [k, /token|cookie|authorization|password|key|base64|rawImage|bytes/i.test(k) ? '[REDACTED]' : visit(x, depth + 1)]));
        return v;
    }
    return visit(value);
}
function summary(j) {
    return { diagnosis: require('./jobErrorExplanation')(j), errorCode: j.errorCode, id: j.id, kind: j.kind, status: j.status, account: j.account, endpoint: j.endpoint,
        model: j.params.videoModel || j.params.imageModel, prompt: j.params.prompt?.slice(0, 100), createdAt: j.createdAt,
        startedAt: j.startedAt, finishedAt: j.finishedAt, durationMs: (j.finishedAt || Date.now()) - j.createdAt,
        error: j.error?.slice(0, 250), errorCategory: j.errorCategory };
}
function list({ status, query = '', page = 1, from, to } = {}) {
    const inRange = [...jobs.values()].reverse().filter(j => (from === undefined || j.createdAt >= from) && (to === undefined || j.createdAt <= to) && `${j.id} ${j.account || ''} ${j.params.prompt || ''} ${j.error || ''}`.toLowerCase().includes(query.toLowerCase()));
    const rangeTotals = { queued: 0, running: 0, succeeded: 0, failed: 0, cancelled: 0 };
    for (const j of inRange) rangeTotals[j.status]++;
    const filtered = inRange.filter(j => !status || status === 'all' || j.status === status);
    return { totals: { ...totals }, rangeTotals, retained: jobs.size, total: filtered.length, page, pageSize: 50, jobs: filtered.slice((page - 1) * 50, page * 50).map(summary) };
}
module.exports = { middleware, params, create, start, finish, log, note, noteFor, category, safeObject, list,
    current: () => context.getStore(), run: (id, fn) => context.run(id, fn), get: id => { const j = jobs.get(id); if (j) j.diagnosis = require('./jobErrorExplanation')(j); return j; } };
