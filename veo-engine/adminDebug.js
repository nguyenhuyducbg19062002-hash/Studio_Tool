const crypto = require('crypto');
const fs = require('fs');
const path = require('path');
const bootId = crypto.randomUUID();
const events = [];
let sequence = 0;
const settingsFile = path.join(require('./appPaths').WRITE_DIR, 'data', 'debug_ui_settings.json');

function redact(value) {
    return String(value)
        .replace(/\bsp07v[1357][a-z0-9]+\b/gi, '[SP07_TOKEN_REDACTED]')
        .replace(/\b(cookie|set-cookie)\s*[:=][^\r\n]*/gi, '$1: [REDACTED]')
        .replace(/\b(Bearer\s+)[^\s"',;]+/gi, '$1[REDACTED]')
        .replace(/((?:cookie|authorization|access_token|refresh_token|serverToken|token|api[-_]?key|password|SAPISID|__Secure-[\w-]+)\s*["']?\s*[:=]\s*["']?)[^\s"'\r\n,;]+/gi, '$1[REDACTED]')
        .replace(/(https?:\/\/)[^\s/@]+:[^\s/@]+@/gi, '$1[REDACTED]@')
        .slice(0, 12000);
}

function record(message, level) {
    const text = redact(message);
    level ||= /❌|\blỗi\b|error|failed|FLOW_RPC_E_/iu.test(text) ? 'error' : /⚠|chậm|retry|429|reset/iu.test(text) ? 'warn' : 'info';
    events.push({ id: ++sequence, timestamp: new Date().toISOString(), level, text });
    if (events.length > 5000) events.splice(0, events.length - 5000);
}

function read(since = 0) {
    return { bootId, cursor: sequence, oldestId: events[0]?.id || 0, truncated: since > 0 && since < (events[0]?.id || 0) - 1, events: events.filter(e => e.id > since) };
}

function install(app, { queue, metrics, getFetcher }) {
    const { createAuth, readKey } = require('./apiAuth');
    const auth = createAuth(readKey(), true);

    const adminAuth = auth;

    app.get('/api/admin/ui-settings', adminAuth, (req, res) => {
        try {
            if (fs.existsSync(settingsFile)) {
                const data = JSON.parse(fs.readFileSync(settingsFile, 'utf8'));
                return res.set('Cache-Control', 'no-store').json({ success: true, settings: data });
            }
        } catch (_) {}
        return res.set('Cache-Control', 'no-store').json({ success: true, settings: {} });
    });

    app.post('/api/admin/ui-settings', adminAuth, (req, res) => {
        try {
            const settings = req.body || {};
            fs.mkdirSync(path.dirname(settingsFile), { recursive: true });
            fs.writeFileSync(settingsFile, JSON.stringify(settings, null, 2), 'utf8');
            return res.json({ success: true });
        } catch (e) {
            return res.status(500).json({ success: false, error: e.message });
        }
    });

    app.get('/api/admin/jobs', adminAuth, (req, res) => {
        const from = req.query.from === undefined ? undefined : Number(req.query.from), to = req.query.to === undefined ? undefined : Number(req.query.to);
        if ([from, to].some(n => n !== undefined && (!Number.isSafeInteger(n) || n < 0)) || (from !== undefined && to !== undefined && from > to)) return res.status(400).json({ success: false, error: 'Khoảng thời gian không hợp lệ' });
        return res.set('Cache-Control', 'no-store').json({ success: true, ...require('./jobDiagnostics').list({ from, to, status: String(req.query.status || 'all'), query: String(req.query.q || '').slice(0, 200), page: Math.max(1, Math.min(1000, parseInt(req.query.page, 10) || 1)) }) });
    });

    app.get('/api/admin/jobs/:id', adminAuth, (req, res) => {
        const job = require('./jobDiagnostics').get(req.params.id);
        if (!job) return res.status(404).json({ success: false, error: 'Job đã hết lịch sử hoặc không tồn tại' });
        return res.set('Cache-Control', 'no-store').json({ success: true, job });
    });

    app.get('/api/admin/ip', adminAuth, async (req, res) => {
        const proxyManager = require('./proxyManager');
        const force = req.query.refresh === '1' || req.query.force === '1';
        const ipInfo = await proxyManager.getCurrentPublicIp(force);
        return res.set('Cache-Control', 'no-store').json({ success: true, ...ipInfo });
    });

    app.post('/api/admin/ip/refresh', adminAuth, async (req, res) => {
        const proxyManager = require('./proxyManager');
        const ipInfo = await proxyManager.getCurrentPublicIp(true);
        return res.set('Cache-Control', 'no-store').json({ success: true, ...ipInfo });
    });

    app.get('/api/admin/debug', adminAuth, (req, res) => {
        const fetcher = getFetcher();
        const pool = fetcher?.snapshot?.();
        const proxyManager = require('./proxyManager');
        res.set('Cache-Control', 'no-store').json({
            success: true, ...read(Math.max(0, Number(req.query.since) || 0)),
            queue: queue.snapshot(), maxPendingPerKind: queue.maxPending,
            metrics, runtime: { uptimeSeconds: process.uptime(), memory: process.memoryUsage(), ...require('./runtimeProfile').snapshot() },
            jobTotals: require('./jobDiagnostics').list().totals,
            recovery: require('./recoveryStatus').snapshot(),
            captcha: { ready: !!fetcher?.isReady, queued: fetcher?._queue?.length || 0, pumping: !!fetcher?._pumping, resetting: !!fetcher?._resetting, lastError: fetcher?.lastError ? redact(fetcher.lastError) : null },
            captchaPool: pool ? { ...pool, workers: pool.workers.map(w => ({ ...w, lastError: w.lastError ? redact(w.lastError) : null })) } : null,
            currentIp: proxyManager.getCachedPublicIp(),
            proxies: {
                ...Object.fromEntries(Object.entries(proxyManager.getStatus()).filter(([key]) => key !== 'currentRaw')),
                workers: proxyManager.getWorkerStatusList(pool?.workers || []).map(({ assignedRaw, ...worker }) => worker),
                logs: proxyManager.getLogs()
            },
            rpcAccounts: [...require('./accountRpcGate').accounts].map(([account, state]) => ({ account, failures: state.failures, cooldownMs: Math.max(0, state.cooldownUntil - Date.now()) }))
        });
    });
}

module.exports = { record, read, redact, install };
