// proxyManager.js - Quản lý danh sách proxy, xoay proxy và cấp quyền auth cho Selenium Chrome
const fs = require('fs');
const path = require('path');
const os = require('os');
const axios = require('axios');

const DATA_DIR = path.join(require('./appPaths').resolveWriteDir({ codeDir: __dirname }), 'data');
const PROXIES_FILE = path.join(DATA_DIR, 'proxies.txt');
const STATE_FILE = path.join(DATA_DIR, 'proxy-state.json');
const TEMP_DIR = path.join(require('./appPaths').resolveWriteDir({ codeDir: __dirname }), '__TEMP__', 'proxy_auth_extension');

// Đảm bảo thư mục data tồn tại
if (!fs.existsSync(DATA_DIR)) {
    try { fs.mkdirSync(DATA_DIR, { recursive: true }); } catch (_) {}
}

let proxyList = [];
let currentIndex = 0;
let autoRotateOnError = true;
let useProxyForRequests = false; // Mặc định không tích: request API (tạo ảnh, video, vid) dùng IP gốc, chỉ lấy captcha bằng proxy!
let rotationLogs = [];
let workerAssignments = {}; // workerIndex -> proxyIndex
let providerCache = {};
let providerCooldowns = {};
let rotation = { stage: 'idle', at: null, reason: null, error: null };
const providerPending = new Map();

function parseProxy(line) {
    if (!line || typeof line !== 'string') return null;
    let raw = line.trim();
    if (!raw || raw.startsWith('#') || raw.startsWith('//')) return null;
    const source = require('./sp07Proxy').tokenInfo(raw);
    if (source) {
        const cached = providerCache[source.sourceId];
        const endpoint = cached && !require('./sp07Proxy').tokenInfo(cached.endpoint) && parseProxy(cached.endpoint);
        return { ...(endpoint || {}), ...source, raw, resolved: !!endpoint,
            chromeFlag: endpoint?.chromeFlag || 'SP07 (chưa lấy proxy)', providerIp: cached?.ip || null,
            expiresAt: cached?.expiresAt || null };
    }

    let protocol = 'http:';
    let host = '';
    let port = '';
    let username = '';
    let password = '';

    if (raw.startsWith('socks5://') || raw.startsWith('socks5h://')) {
        protocol = 'socks5:';
        raw = raw.replace(/^socks5h?:\/\//i, '');
    } else if (raw.startsWith('socks4://')) {
        protocol = 'socks4:';
        raw = raw.replace(/^socks4:\/\//i, '');
    } else if (raw.startsWith('https://')) {
        protocol = 'https:';
        raw = raw.replace(/^https:\/\//i, '');
    } else if (raw.startsWith('http://')) {
        protocol = 'http:';
        raw = raw.replace(/^http:\/\//i, '');
    }

    if (raw.includes('@')) {
        const atIdx = raw.lastIndexOf('@');
        const authPart = raw.substring(0, atIdx);
        const hostPart = raw.substring(atIdx + 1);
        const colonAuth = authPart.indexOf(':');
        if (colonAuth !== -1) {
            username = decodeURIComponent(authPart.substring(0, colonAuth));
            password = decodeURIComponent(authPart.substring(colonAuth + 1));
        } else {
            username = decodeURIComponent(authPart);
        }
        const [h, pt] = hostPart.split(':');
        host = h ? h.trim() : '';
        port = pt ? pt.trim() : '';
    } else {
        const parts = raw.split(':').map(p => p.trim());
        if (parts.length === 4) {
            // host:port:user:pass
            [host, port, username, password] = parts;
        } else if (parts.length === 2) {
            // host:port
            [host, port] = parts;
        } else {
            return null;
        }
    }

    if (!host || !port) return null;

    const chromeFlag = `${protocol}//${host}:${port}`;
    const url = username && password 
        ? `${protocol}//${encodeURIComponent(username)}:${encodeURIComponent(password)}@${host}:${port}`
        : `${protocol}//${host}:${port}`;

    return {
        raw: line.trim(),
        protocol: protocol.replace(':', ''),
        host,
        port: parseInt(port, 10) || port,
        username,
        password,
        chromeFlag,
        url,
        hasAuth: Boolean(username && password)
    };
}

let lastProxiesMtime = 0;
let lastStateMtime = 0;

function syncWithDisk() {
    try {
        let needReload = false;
        if (fs.existsSync(PROXIES_FILE)) {
            const mtime = fs.statSync(PROXIES_FILE).mtimeMs;
            if (mtime > lastProxiesMtime) {
                lastProxiesMtime = mtime;
                needReload = true;
            }
        }
        if (fs.existsSync(STATE_FILE)) {
            const mtime = fs.statSync(STATE_FILE).mtimeMs;
            if (mtime > lastStateMtime) {
                lastStateMtime = mtime;
                needReload = true;
            }
        }
        if (needReload) {
            loadProxies(false);
        }
    } catch (_) {}
}

function loadState() {
    try {
        if (fs.existsSync(STATE_FILE)) {
            lastStateMtime = fs.statSync(STATE_FILE).mtimeMs;
            const data = JSON.parse(fs.readFileSync(STATE_FILE, 'utf8'));
            if (typeof data.currentIndex === 'number') currentIndex = data.currentIndex;
            if (typeof data.autoRotateOnError === 'boolean') autoRotateOnError = data.autoRotateOnError;
            if (typeof data.useProxyForRequests === 'boolean') useProxyForRequests = data.useProxyForRequests;
            if (data.workerAssignments && typeof data.workerAssignments === 'object') {
                workerAssignments = data.workerAssignments;
            }
            if (data.providerCache) providerCache = data.providerCache;
            if (data.providerCooldowns) providerCooldowns = data.providerCooldowns;
            if (data.rotation) rotation = data.rotation;
            if (Array.isArray(data.rotationLogs)) rotationLogs = data.rotationLogs.slice(0, 60);
        }
    } catch (_) {}
}

function saveState() {
    try {
        fs.writeFileSync(STATE_FILE, JSON.stringify({
            currentIndex,
            autoRotateOnError,
            useProxyForRequests,
            workerAssignments,
            providerCache,
            providerCooldowns,
            rotation,
            rotationLogs,
            updatedAt: Date.now()
        }, null, 2), 'utf8');
        if (fs.existsSync(STATE_FILE)) lastStateMtime = fs.statSync(STATE_FILE).mtimeMs;
    } catch (_) {}
}

function loadProxies(persist = true) {
    loadState();
    proxyList = [];
    if (fs.existsSync(PROXIES_FILE)) {
        try {
            lastProxiesMtime = fs.statSync(PROXIES_FILE).mtimeMs;
            const content = fs.readFileSync(PROXIES_FILE, 'utf8');
            const lines = content.split(/\r?\n/);
            lines.forEach(line => {
                const parsed = parseProxy(line);
                if (parsed) proxyList.push(parsed);
            });
        } catch (e) {
            console.error('Lỗi đọc file proxies.txt:', e.message);
        }
    }
    if (proxyList.length === 0) {
        currentIndex = 0;
        workerAssignments = {};
    } else if (currentIndex >= proxyList.length || currentIndex < 0) {
        currentIndex = 0;
    }
    if (persist) saveState();
}

function saveProxies(text, autoRotate = true, proxyForRequests = undefined) {
    if (!fs.existsSync(DATA_DIR)) fs.mkdirSync(DATA_DIR, { recursive: true });
    fs.writeFileSync(PROXIES_FILE, text || '', 'utf8');
    autoRotateOnError = Boolean(autoRotate);
    if (typeof proxyForRequests === 'boolean') {
        useProxyForRequests = proxyForRequests;
    }
    saveState();
    loadProxies();
    addLog(`Đã lưu ${proxyList.length} proxy vào danh sách (Gửi request qua proxy: ${useProxyForRequests ? 'BẬT' : 'TẮT - IP gốc'})`, 'info');
    return {
        count: proxyList.length,
        proxies: proxyList,
        status: getStatus()
    };
}

function getRawProxiesText() {
    syncWithDisk();
    if (fs.existsSync(PROXIES_FILE)) {
        try {
            return fs.readFileSync(PROXIES_FILE, 'utf8');
        } catch (_) {}
    }
    return '';
}

function getProxies() {
    syncWithDisk();
    return proxyList;
}

function hasProxies() {
    syncWithDisk();
    return proxyList.length > 0;
}

function isAutoRotateEnabled() {
    syncWithDisk();
    return autoRotateOnError;
}

function getCurrentProxy() {
    syncWithDisk();
    if (proxyList.length === 0) return null;
    if (currentIndex >= proxyList.length || currentIndex < 0) currentIndex = 0;
    return proxyList[currentIndex];
}

function getWorkerProxy(workerIndex = 0) {
    syncWithDisk();
    if (proxyList.length === 0) return null;
    let idx = workerAssignments[workerIndex];
    if (typeof idx !== 'number' || idx < 0 || idx >= proxyList.length) {
        idx = (workerIndex + currentIndex) % proxyList.length;
    }
    return proxyList[idx] || proxyList[0];
}

function setWorkerProxyIndex(workerIndex = 0, proxyIndex = 0) {
    if (proxyList.length === 0) return null;
    if (proxyIndex >= 0 && proxyIndex < proxyList.length) {
        workerAssignments[workerIndex] = proxyIndex;
        saveState();
        addLog(`Gán Chrome #${workerIndex + 1} -> Proxy [${proxyIndex + 1}/${proxyList.length}]: ${proxyList[proxyIndex].chromeFlag}`, 'info');
        return proxyList[proxyIndex];
    }
    return getWorkerProxy(workerIndex);
}

function rotateWorkerProxy(workerIndex = 0, reason = 'manual') {
    if (proxyList.length === 0) return null;
    let cur = workerAssignments[workerIndex];
    if (typeof cur !== 'number') cur = (workerIndex + currentIndex) % proxyList.length;
    const nextIdx = (cur + 1) % proxyList.length;
    workerAssignments[workerIndex] = nextIdx;
    saveState();
    const nextProxy = proxyList[nextIdx];
    const reasonText = reason === 'captcha_error' 
        ? 'Lỗi giải captcha' 
        : (reason === 'consecutive_errors' ? 'Lỗi liên tiếp' 
        : (reason === 'unusual_activity' ? 'Google Flow chặn Unusual Activity' : 'Thủ công'));
    addLog(`Đổi Chrome #${workerIndex + 1} sang Proxy [${nextIdx + 1}/${proxyList.length}]: ${nextProxy.chromeFlag} (${reasonText})`, 'warn');
    return nextProxy;
}

function rotateProxy(reason = 'manual') {
    if (proxyList.length === 0) return null;
    const oldIndex = currentIndex;
    currentIndex = (currentIndex + 1) % proxyList.length;
    const newProxy = proxyList[currentIndex];
    saveState();

    const reasonText = reason === 'consecutive_errors' 
        ? 'Lỗi captcha/kết nối liên tiếp' 
        : (reason === 'init_failed' ? 'Lỗi khởi động trình duyệt' 
        : (reason === 'unusual_activity' ? 'Google Flow chặn Unusual Activity' : 'Người dùng chuyển đổi'));

    addLog(`Đổi proxy chính [${currentIndex + 1}/${proxyList.length}]: ${newProxy.chromeFlag} (${reasonText})`, 'warn');
    return newProxy;
}

function rotateAllWorkers(reason = 'manual') {
    if (proxyList.length === 0) return [];
    rotateProxy(reason);
    const newProxies = [];
    for (let i = 0; i < 10; i++) {
        if (workerAssignments[i] !== undefined || i < 4) {
            const p = rotateWorkerProxy(i, reason);
            if (p) newProxies.push(p);
        }
    }
    return newProxies;
}

function setProxyIndex(index) {
    if (index >= 0 && index < proxyList.length) {
        currentIndex = index;
        saveState();
        addLog(`Chọn proxy chính [${currentIndex + 1}/${proxyList.length}]: ${proxyList[currentIndex].chromeFlag}`, 'info');
        return proxyList[currentIndex];
    }
    return getCurrentProxy();
}

function addLog(message, type = 'info') {
    message = require('./adminDebug').redact(message);
    const time = new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
    const logItem = { time, timestamp: new Date().toISOString(), message, type };
    rotationLogs.unshift(logItem);
    if (rotationLogs.length > 60) rotationLogs.pop();
    console.log(`🌐 [ProxyManager] ${message}`);
    saveState();
    require('./adminDebug').record('[PROXY] ' + message, type);
}

function setRotationState(stage, details = {}) {
    if (details.error) details = { ...details, error: require('./adminDebug').redact(details.error) };
    rotation = { ...rotation, ...details, stage, at: Date.now() };
    saveState();
    return rotation;
}

async function resolveProvider(source, renew = false) {
    if (!source?.provider) return source;
    const id = source.sourceId;
    const pending = providerPending.get(id);
    if (pending) {
        if (pending.renew === renew) return pending.task;
        // A current-proxy lookup cannot satisfy an explicit new-IP request.
        await pending.task.catch(() => {});
        return resolveProvider(source, renew);
    }
    const task = (async () => {
        const cooldown = providerCooldowns[id];
        if (renew && cooldown?.retryAt > Date.now()) {
            const retryAfterSeconds = Math.ceil((cooldown.retryAt - Date.now()) / 1000);
            throw Object.assign(new Error(`SP07 cần chờ thêm ${retryAfterSeconds} giây trước khi lấy IP mới`), {
                code: 'SP07_COOLDOWN', httpStatus: 429, providerStatusCode: cooldown.providerStatusCode,
                retryAt: cooldown.retryAt, retryAfterSeconds
            });
        }
        setRotationState(renew ? 'requesting-new-ip' : 'loading-current', { error: null, sourceId: id, retryAt: null, errorCode: null, providerStatusCode: null });
        const cached = await require('./sp07Proxy').requestProxy(source, renew ? 'get_new' : 'current');
        const endpoint = parseProxy(cached.endpoint);
        if (!endpoint || endpoint.provider || !Number.isInteger(endpoint.port) || endpoint.port < 1 || endpoint.port > 65535) throw new Error('SP07 trả địa chỉ proxy không hợp lệ');
        if (renew && cached.ip && providerCache[id]?.ip === cached.ip) throw Object.assign(new Error('SP07 chưa đổi IP; nhà cung cấp vẫn trả IP cũ'), { code: 'SP07_IP_UNCHANGED' });
        const previousIp = providerCache[id]?.ip || null;
        if (renew) delete providerCooldowns[id];
        providerCache[id] = cached;
        saveState();
        proxyList = proxyList.map(p => p.sourceId === id ? parseProxy(p.raw) : p);
        setRotationState('ip-ready', { previousIp, currentIp: cached.ip, error: null });
        addLog(`SP07 ${renew ? 'đổi IP' : 'lấy proxy hiện tại'}: ${previousIp || 'chưa biết'} → ${cached.ip || 'chưa xác minh'} · ${endpoint.chromeFlag}`, 'info');
        return parseProxy(source.raw || source.token);
    })().catch(error => {
        if (renew && error.retryAt > Date.now()) providerCooldowns[id] = { retryAt: error.retryAt, providerStatusCode: error.providerStatusCode };
        setRotationState(error.retryAt > Date.now() ? 'waiting-provider' : 'failed', {
            sourceId: id, error: error.message, errorCode: error.code || null, providerStatusCode: error.providerStatusCode || null, retryAt: error.retryAt || null
        });
        // Manual rotation logs once at its caller; initial/current lookups log here.
        if (!renew) addLog(error.message, 'error');
        throw error;
    }).finally(() => providerPending.delete(id));
    providerPending.set(id, { renew, task });
    return task;
}

async function ensureProviders() {
    syncWithDisk();
    const sources = [...new Map(proxyList.filter(p => p.provider && (!p.resolved || p.expiresAt && p.expiresAt <= Date.now())).map(p => [p.sourceId, p])).values()];
    for (const source of sources) await resolveProvider(source);
}

function getLogs() {
    return rotationLogs;
}

function getWorkerStatusList(activeWorkers = []) {
    const FINGERPRINT_PRESETS = [
        'Windows 11 (1080p, 8 Cores)',
        'macOS Apple Silicon (1440p, 12 Cores)',
        'Windows 10 Laptop (864p, 16 Cores)',
        'Ubuntu Linux (1200p, 8 Cores)'
    ];
    const count = Math.max(activeWorkers.length, 3);
    const list = [];
    for (let i = 0; i < count; i++) {
        const p = getWorkerProxy(i);
        const liveWorker = activeWorkers[i] || null;
        list.push({
            id: i + 1,
            workerIndex: i,
            assignedProxy: p ? p.chromeFlag : 'Trực tiếp (Không Proxy)',
            assignedRaw: p ? p.raw : '',
            assignedIndex: p ? proxyList.indexOf(p) : -1,
            sourceId: p?.sourceId || null,
            hasAuth: p ? p.hasAuth : false,
            ready: liveWorker ? liveWorker.ready : false,
            active: liveWorker ? liveWorker.active : 0,
            lastError: liveWorker ? liveWorker.lastError : null,
            fingerprint: liveWorker?.fingerprint || FINGERPRINT_PRESETS[i % FINGERPRINT_PRESETS.length]
        });
    }
    return list;
}

function getStatus() {
    syncWithDisk();
    const current = getCurrentProxy();
    return {
        total: proxyList.length,
        currentIndex,
        currentProxy: current ? current.chromeFlag : 'Trực tiếp (Không Proxy)',
        currentRaw: current ? current.raw : '',
        currentSourceId: current?.sourceId || null,
        currentHasAuth: current ? current.hasAuth : false,
        workerAssignments,
        autoRotateOnError,
        useProxyForRequests,
        hasProxies: proxyList.length > 0,
        providers: proxyList.filter(p => p.provider).map(p => ({ sourceId: p.sourceId, provider: p.provider, resolved: p.resolved, endpoint: p.chromeFlag, ip: p.providerIp, expiresAt: p.expiresAt, retryAt: providerCooldowns[p.sourceId]?.retryAt || null })), rotation
    };
}

function isProxyForRequestsEnabled() {
    syncWithDisk();
    return Boolean(useProxyForRequests);
}

function setProxyForRequests(enabled) {
    syncWithDisk();
    useProxyForRequests = Boolean(enabled);
    saveState();
    addLog(`Chế độ gửi request qua Proxy: ${useProxyForRequests ? 'BẬT (Gửi request qua Proxy)' : 'TẮT (Chỉ dùng Proxy cho Captcha, request dùng IP gốc)'}`, 'info');
    return useProxyForRequests;
}

// Tạo Chrome Extension xác thực proxy riêng biệt theo từng proxy credentials
function getAuthExtensionPath(proxyInfo) {
    if (!proxyInfo || !proxyInfo.hasAuth) return null;
    try {
        const crypto = require('crypto');
        const hash = crypto.createHash('md5')
            .update(`${proxyInfo.protocol}_${proxyInfo.host}_${proxyInfo.port}_${proxyInfo.username}`)
            .digest('hex')
            .substring(0, 10);
        const extDir = path.join(require('./appPaths').resolveWriteDir({ codeDir: __dirname }), '__TEMP__', `proxy_auth_${hash}`);
        if (!fs.existsSync(extDir)) fs.mkdirSync(extDir, { recursive: true });

        const manifest = {
            manifest_version: 3,
            name: `Proxy Auth ${proxyInfo.host}`,
            version: "1.0.0",
            permissions: [
                "webRequest",
                "webRequestAuthProvider"
            ],
            host_permissions: [
                "<all_urls>"
            ],
            background: {
                service_worker: "background.js"
            }
        };

        const backgroundJs = `
chrome.webRequest.onAuthRequired.addListener(
    function(details) {
        return {
            authCredentials: {
                username: ${JSON.stringify(proxyInfo.username)},
                password: ${JSON.stringify(proxyInfo.password)}
            }
        };
    },
    { urls: ["<all_urls>"] }
);
`;

        fs.writeFileSync(path.join(extDir, 'manifest.json'), JSON.stringify(manifest, null, 2), 'utf8');
        fs.writeFileSync(path.join(extDir, 'background.js'), backgroundJs, 'utf8');
        return extDir;
    } catch (e) {
        console.warn('Lỗi tạo extension xác thực proxy:', e.message);
        return null;
    }
}

// Kiểm tra proxy trực tiếp kết hợp kiểm tra kết nối tới trang Captcha Google Flow
async function testProxyConnection(proxyInput = null) {
    let pInfo = null;
    if (proxyInput) {
        pInfo = typeof proxyInput === 'string' ? parseProxy(proxyInput) : proxyInput;
    } else {
        pInfo = getCurrentProxy();
    }

    if (!pInfo) {
        return {
            success: false,
            error: 'Chưa có cấu hình proxy để kiểm tra',
            flowOk: false,
            flowPingMs: 0,
            flowStatus: 'Chưa có proxy'
        };
    }

    const t0 = Date.now();
    try {
        let httpsAgent = null;
        if (pInfo.protocol.startsWith('http')) {
            const { HttpsProxyAgent } = require('https-proxy-agent');
            httpsAgent = new HttpsProxyAgent(pInfo.url);
        }

        const client = axios.create({
            timeout: 12000,
            httpsAgent: httpsAgent || undefined,
            proxy: false
        });

        // 1. Kiểm tra IP ra ngoài
        let ip = 'N/A';
        let latencyMs = 0;
        try {
            const res = await client.get('https://api.ipify.org?format=json', { timeout: 8000 });
            latencyMs = Date.now() - t0;
            ip = res.data && res.data.ip ? res.data.ip : 'N/A';
        } catch (_) {
            latencyMs = Date.now() - t0;
            try {
                const res2 = await client.get('http://ip-api.com/json/?fields=query', { timeout: 6000 });
                ip = res2.data?.query || 'N/A';
            } catch (_) {}
        }

        // 2. Kiểm tra kết nối tới trang Captcha Google Flow (flow.google.com)
        const tFlow = Date.now();
        let flowOk = false;
        let flowPingMs = 0;
        let flowStatus = '';
        let flowError = null;
        try {
            const flowRes = await client.get('https://flow.google.com/', {
                timeout: 10000,
                headers: {
                    'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36'
                },
                validateStatus: () => true
            });
            flowPingMs = Date.now() - tFlow;
            if (flowRes.status >= 200 && flowRes.status < 400) {
                flowOk = true;
                flowStatus = `HTTP ${flowRes.status} (OK - Vào được trang Captcha)`;
            } else if (flowRes.status === 403 || flowRes.status === 429) {
                flowOk = false;
                flowStatus = `HTTP ${flowRes.status} (Google Flow chặn IP)`;
                flowError = `Google Flow chặn IP (HTTP ${flowRes.status})`;
            } else {
                flowOk = true;
                flowStatus = `HTTP ${flowRes.status}`;
            }
        } catch (fErr) {
            flowPingMs = Date.now() - tFlow;
            flowOk = false;
            flowStatus = 'Không kết nối được Google Flow';
            flowError = fErr.message;
        }

        const isSuccess = (ip !== 'N/A') || flowOk;
        return {
            success: isSuccess,
            ip,
            latencyMs,
            proxy: pInfo.chromeFlag,
            raw: pInfo.raw,
            flowOk,
            flowPingMs,
            flowStatus,
            flowError: flowError || undefined,
            error: isSuccess ? undefined : (flowError || 'Không thể kết nối qua proxy')
        };
    } catch (e) {
        return {
            success: false,
            error: e.message || 'Không thể kết nối qua proxy',
            latencyMs: Date.now() - t0,
            proxy: pInfo.chromeFlag,
            raw: pInfo.raw,
            flowOk: false,
            flowPingMs: Date.now() - t0,
            flowStatus: 'Lỗi kết nối'
        };
    }
}

// Kiểm tra toàn bộ danh sách proxy (test song song có giới hạn)
async function testAllProxies() {
    syncWithDisk();
    if (proxyList.length === 0) {
        return { success: false, total: 0, results: [], error: 'Chưa có proxy nào trong danh sách' };
    }
    const results = [];
    const limit = 5;
    for (let i = 0; i < proxyList.length; i += limit) {
        const batch = proxyList.slice(i, i + limit);
        const batchResults = await Promise.all(batch.map((p, idx) => 
            testProxyConnection(p).then(res => ({
                index: i + idx,
                proxyIndex: i + idx + 1,
                ...res
            }))
        ));
        results.push(...batchResults);
    }
    const liveCount = results.filter(r => r.success && r.flowOk).length;
    return {
        success: true,
        total: proxyList.length,
        liveCount,
        results
    };
}

// --- QUẢN LÝ IP HIỆN TẠI (PUBLIC IP MONITORING) ---
let cachedPublicIp = {
    ip: 'Đang kiểm tra...',
    country: '',
    city: '',
    isp: '',
    latencyMs: 0,
    updatedAt: 0,
    success: false,
    serverIp: 'N/A',
    isSystemProxy: false
};
let isCheckingIp = false;
let lastIpCheckTime = 0;
let ipRevision = 0;
function invalidatePublicIp() {
    ipRevision++;
    lastIpCheckTime = 0;
    cachedPublicIp = { ...cachedPublicIp, ip: 'Đang kiểm tra...', updatedAt: 0, success: false };
}

async function getCurrentPublicIp(force = false) {
    const revision = ipRevision;
    const now = Date.now();
    if (!force && cachedPublicIp.updatedAt > 0 && (now - lastIpCheckTime < 15000)) {
        return cachedPublicIp;
    }
    if (isCheckingIp && cachedPublicIp.updatedAt > 0) {
        return cachedPublicIp;
    }
    isCheckingIp = true;
    const t0 = Date.now();
    try {
        // 1. Kiểm tra IP từ chính Chrome Captcha Worker (nơi trực tiếp giải captcha và nhận Proxy Full Máy / System Proxy)
        let chromeIpData = null;
        try {
            const utils = require('./utils');
            const fetcher = utils.getSeleniumFetcher();
            if (fetcher && typeof fetcher.getBrowserPublicIp === 'function') {
                chromeIpData = await fetcher.getBrowserPublicIp();
            }
        } catch (_) {}

        // 2. Kiểm tra IP của Node.js Server (card mạng gốc của VPS/máy tính)
        let serverIp = 'N/A';
        let serverCountry = '';
        let serverCity = '';
        let serverIsp = '';
        let serverLatencyMs = 0;

        try {
            const res = await axios.get('http://ip-api.com/json/?fields=query,country,city,isp,status', { timeout: 3500 });
            serverLatencyMs = Date.now() - t0;
            if (res.data && res.data.status === 'success' && res.data.query) {
                serverIp = res.data.query;
                serverCountry = res.data.country || '';
                serverCity = res.data.city || '';
                serverIsp = res.data.isp || '';
            }
        } catch (_) {}

        if (serverIp === 'N/A') {
            try {
                const res2 = await axios.get('https://api.ipify.org?format=json', { timeout: 3500 });
                serverLatencyMs = Date.now() - t0;
                if (res2.data && res2.data.ip) serverIp = res2.data.ip;
            } catch (_) {}
        }

        // 3. Quyết định IP hiển thị:
        // - Nếu Chrome Captcha đã sẵn sàng và có IP: Ưu tiên IP của Chrome (vì Chrome nhận Proxy full máy của Windows!)
        // - Nếu Chrome chưa mở: Dùng IP của Server
        let finalIp = 'N/A';
        let finalCountry = '';
        let finalCity = '';
        let finalIsp = '';
        let finalLatency = 0;
        let isSystemProxy = false;
        let source = 'server';

        if (chromeIpData && chromeIpData.ip) {
            finalIp = chromeIpData.ip;
            finalCountry = chromeIpData.country || serverCountry;
            finalCity = chromeIpData.city || serverCity;
            finalIsp = chromeIpData.isp || serverIsp;
            finalLatency = chromeIpData.latencyMs || serverLatencyMs;
            source = 'chrome_captcha';
            isSystemProxy = (serverIp !== 'N/A' && finalIp !== serverIp);
        } else if (serverIp !== 'N/A') {
            finalIp = serverIp;
            finalCountry = serverCountry;
            finalCity = serverCity;
            finalIsp = serverIsp;
            finalLatency = serverLatencyMs;
            source = 'server';
        }

        if (finalIp !== 'N/A' && revision === ipRevision) {
            cachedPublicIp = {
                ip: finalIp,
                country: finalCountry,
                city: finalCity,
                isp: finalIsp,
                latencyMs: finalLatency,
                updatedAt: Date.now(),
                success: true,
                serverIp,
                source,
                isSystemProxy
            };
            lastIpCheckTime = Date.now();
        }
        return cachedPublicIp;
    } catch (err) {
        return cachedPublicIp;
    } finally {
        isCheckingIp = false;
    }
}

function getCachedPublicIp() {
    // Nếu chưa từng lấy, trigger chạy ngầm
    if (cachedPublicIp.updatedAt === 0 && !isCheckingIp) {
        getCurrentPublicIp().catch(() => {});
    }
    return cachedPublicIp;
}

// Tự động load danh sách ban đầu & kiểm tra IP khởi động ngầm
loadProxies();
setTimeout(() => { getCurrentPublicIp().catch(() => {}); }, 1500);

module.exports = {
    invalidatePublicIp,
    ensureProviders,
    resolveProvider,
    setRotationState,
    loadProxies,
    saveProxies,
    getRawProxiesText,
    getProxies,
    hasProxies,
    isAutoRotateEnabled,
    getCurrentProxy,
    rotateProxy,
    setProxyIndex,
    getWorkerProxy,
    setWorkerProxyIndex,
    rotateWorkerProxy,
    rotateAllWorkers,
    getWorkerStatusList,
    getStatus,
    isProxyForRequestsEnabled,
    setProxyForRequests,
    addLog,
    getLogs,
    parseProxy,
    getAuthExtensionPath,
    testProxyConnection,
    testAllProxies,
    getCurrentPublicIp,
    getCachedPublicIp
};

