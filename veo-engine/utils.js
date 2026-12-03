const fs = require('fs');
const path = require('path');
const axios = require('axios');
const flowControl = require('./flowControl');
flowControl.install(axios);
const rpcGate = require('./accountRpcGate');
const sharp = require('sharp');
const { v4: uuidv4 } = require('uuid');
const https = require('https');

// Reuse TLS connections without allowing an unbounded socket storm at high concurrency.
const FLOW_HTTPS_AGENT = new https.Agent({
    keepAlive: true,
    maxSockets: 1024,
    maxFreeSockets: 256,
    scheduling: 'lifo',
    timeout: 120000
});

function parseProxyString(proxyStr) {
    if (!proxyStr || typeof proxyStr !== 'string') return null;
    let raw = proxyStr.trim();
    if (!raw) return null;

    if (!raw.includes('://') && !raw.includes('@')) {
        const parts = raw.split(':');
        if (parts.length === 4) {
            const [host, port, user, pass] = parts;
            return {
                url: `http://${encodeURIComponent(user)}:${encodeURIComponent(pass)}@${host}:${port}`,
                server: `http://${host}:${port}`,
                chromeFlag: `http://${host}:${port}`,
                host,
                port,
                username: user,
                password: pass
            };
        }
        if (parts.length === 2) {
            const [host, port] = parts;
            return {
                url: `http://${host}:${port}`,
                server: `http://${host}:${port}`,
                chromeFlag: `http://${host}:${port}`,
                host,
                port,
                username: '',
                password: ''
            };
        }
    }

    if (!raw.includes('://')) {
        raw = 'http://' + raw;
    }

    try {
        const parsed = new URL(raw);
        const protocol = parsed.protocol || 'http:';
        const host = parsed.hostname;
        const port = parsed.port || (protocol.startsWith('https') ? '443' : '80');
        const username = decodeURIComponent(parsed.username || '');
        const password = decodeURIComponent(parsed.password || '');
        return {
            url: raw,
            server: `${protocol}//${host}:${port}`,
            chromeFlag: `${protocol}//${host}:${port}`,
            host,
            port,
            username,
            password
        };
    } catch (e) {
        return null;
    }
}

const PROXY_AGENT_CACHE = {};
function clearProxyAgentCache() {
    for (const k of Object.keys(PROXY_AGENT_CACHE)) {
        try {
            if (PROXY_AGENT_CACHE[k] && typeof PROXY_AGENT_CACHE[k].destroy === 'function') {
                PROXY_AGENT_CACHE[k].destroy();
            }
        } catch (_) {}
        delete PROXY_AGENT_CACHE[k];
    }
}

function getAgentForAccount(accountName) {
    try {
        const proxyManager = require('./proxyManager');
        // Nếu không tích "Gửi request qua Proxy" -> luôn gửi request bằng IP gốc (chỉ captcha mới dùng proxy)
        if (!proxyManager.isProxyForRequestsEnabled()) {
            return FLOW_HTTPS_AGENT;
        }

        const accs = getAccounts();
        const acc = accountName ? accs[accountName] : null;
        let proxyStr = acc && acc.proxy ? String(acc.proxy).trim() : null;

        // Nếu account không có cấu hình proxy riêng -> tự động lấy proxy hiện tại từ proxyManager
        if (!proxyStr) {
            if (proxyManager.hasProxies()) {
                const currentProxy = proxyManager.getCurrentProxy();
                if (currentProxy && currentProxy.url) {
                    proxyStr = currentProxy.url;
                }
            }
        }

        if (!proxyStr) return FLOW_HTTPS_AGENT;

        const pInfo = parseProxyString(proxyStr);
        if (!pInfo) return FLOW_HTTPS_AGENT;

        if (!PROXY_AGENT_CACHE[pInfo.url]) {
            const { HttpsProxyAgent } = require('https-proxy-agent');
            PROXY_AGENT_CACHE[pInfo.url] = new HttpsProxyAgent(pInfo.url, {
                keepAlive: true,
                maxSockets: 512,
                maxFreeSockets: 128,
                timeout: 60000
            });
            logDebug(`🌐 [Proxy] Đã kích hoạt HttpsProxyAgent cho account "${accountName || 'default'}": ${pInfo.server}`);
        }
        return PROXY_AGENT_CACHE[pInfo.url];
    } catch (e) {
        logDebug(`⚠️ [Proxy] Lỗi khởi tạo proxy agent cho "${accountName || 'default'}": ${e.message}`);
        return FLOW_HTTPS_AGENT;
    }
}

const WRITE_DIR = require('./appPaths').WRITE_DIR;
const BASE_DIR = WRITE_DIR;
const DATA_DIR = path.join(WRITE_DIR, 'data');
const USER_DIR = path.join(DATA_DIR, 'default_user');
const DEFAULT_DOWNLOAD_DIR = path.join(WRITE_DIR, '__DOWNLOADS__');
const TEMP_VIDEO_DIR = path.join(WRITE_DIR, '__TEMP__');

const ACCOUNTS_FILE = path.join(USER_DIR, 'accounts.json');
const SETTINGS_FILE = path.join(USER_DIR, 'settings.json');

// Ensure directories exist
[USER_DIR, DEFAULT_DOWNLOAD_DIR, TEMP_VIDEO_DIR].forEach(dir => {
    if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
});

const IMAGE_API_URL = 'https://flow.google.com/_/AiSandboxAngularFrontend/data/batchexecute';
const VIDEO_API_HOST = 'flow.google.com';
const UPLOAD_API_URL = 'https://flow.google.com/_/AiSandboxAngularFrontend/data/batchexecute';
const FLOW_BASE_URL = 'https://flow.google.com';
const FLOW_BATCHEXECUTE_URL = 'https://flow.google.com/_/AiSandboxAngularFrontend/data/batchexecute';

// Danh sách hồ sơ thiết bị chuẩn Desktop Windows x64 đồng bộ chính xác với Google Chrome thật
const DEVICE_PROFILES = [
    {
        name: 'Windows 11 PC (Chrome 156)',
        type: 'desktop_windows',
        ua: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36',
        platform: '"Windows"',
        platformVersion: '"15.0.0"',
        model: '""',
        mobile: '?0',
        arch: '"x86"',
        bitness: '"64"',
        brands: '"Not_A Brand";v="8", "Chromium";v="156", "Google Chrome";v="156"',
        viewportWidth: '1920',
        dpr: '1',
        deviceMemory: '16'
    },
    {
        name: 'Windows 10 PC (Chrome 156)',
        type: 'desktop_windows',
        ua: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36',
        platform: '"Windows"',
        platformVersion: '"10.0.0"',
        model: '""',
        mobile: '?0',
        arch: '"x86"',
        bitness: '"64"',
        brands: '"Not_A Brand";v="8", "Chromium";v="156", "Google Chrome";v="156"',
        viewportWidth: '1920',
        dpr: '1',
        deviceMemory: '16'
    },
    {
        name: 'Windows 11 PC (Chrome 156 HiDPI)',
        type: 'desktop_windows',
        ua: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36',
        platform: '"Windows"',
        platformVersion: '"15.0.0"',
        model: '""',
        mobile: '?0',
        arch: '"x86"',
        bitness: '"64"',
        brands: '"Not_A Brand";v="8", "Chromium";v="156", "Google Chrome";v="156"',
        viewportWidth: '1920',
        dpr: '1.25',
        deviceMemory: '16'
    },
    {
        name: 'Windows 10 Pro (Chrome 156 32GB)',
        type: 'desktop_windows',
        ua: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36',
        platform: '"Windows"',
        platformVersion: '"10.0.0"',
        model: '""',
        mobile: '?0',
        arch: '"x86"',
        bitness: '"64"',
        brands: '"Not_A Brand";v="8", "Chromium";v="156", "Google Chrome";v="156"',
        viewportWidth: '1920',
        dpr: '1',
        deviceMemory: '32'
    }
];

const ACCEPT_LANGUAGES = [
    'vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7',
    'vi,en-US;q=0.9,en;q=0.8',
    'en-US,en;q=0.9,vi;q=0.8',
    'vi-VN,vi;q=0.9',
    'vi,en;q=0.9,en-GB;q=0.8',
    'en-US,en;q=0.9'
];

// Giữ device profile nhất quán cho mỗi tài khoản trong 20 phút (Session Pinning)
const ACCOUNT_DEVICE_PROFILES = new Map();

function getDeviceProfileForAccount(accountName) {
    const now = Date.now();
    if (accountName) {
        const existing = ACCOUNT_DEVICE_PROFILES.get(accountName);
        if (existing && (now - existing.assignedAt < 20 * 60 * 1000)) {
            return existing;
        }
    }
    const profile = DEVICE_PROFILES[Math.floor(Math.random() * DEVICE_PROFILES.length)];
    const lang = ACCEPT_LANGUAGES[Math.floor(Math.random() * ACCEPT_LANGUAGES.length)];
    const data = { profile, lang, assignedAt: now };
    if (accountName) {
        ACCOUNT_DEVICE_PROFILES.set(accountName, data);
    }
    return data;
}

function getRandomClientHeaders(accountName = null, customOverrides = {}) {
    const { profile, lang } = getDeviceProfileForAccount(accountName);

    return {
        'Accept': '*/*',
        'Accept-Language': lang,
        'Origin': 'https://flow.google.com',
        'Referer': 'https://flow.google.com/',
        'User-Agent': profile.ua,
        'Sec-Ch-Ua': profile.brands,
        'Sec-Ch-Ua-Mobile': profile.mobile,
        'Sec-Ch-Ua-Platform': profile.platform,
        'Sec-Ch-Ua-Platform-Version': profile.platformVersion,
        'Sec-Ch-Ua-Model': profile.model,
        'Sec-Ch-Ua-Arch': profile.arch,
        'Sec-Ch-Ua-Bitness': profile.bitness,
        'Sec-Ch-Prefers-Color-Scheme': '"dark"',
        'Sec-Ch-Viewport-Width': profile.viewportWidth,
        'Sec-Ch-Dpr': profile.dpr,
        'Device-Memory': profile.deviceMemory || '8',
        'Sec-Ch-Ua-Form-Factors': '"Desktop"',
        'Sec-Ch-Ua-Wow64': '?0',
        'Sec-Fetch-Dest': 'empty',
        'Sec-Fetch-Mode': 'cors',
        'Sec-Fetch-Site': 'same-origin',
        'X-Same-Domain': '1',
        'Priority': 'u=1, i',
        ...customOverrides
    };
}

let _lastSnapshot = null;
let _lastSnapshotTime = 0;
function getCachedSnapshot() {
    const now = Date.now();
    if (!_lastSnapshot || (now - _lastSnapshotTime > 50)) {
        _lastSnapshot = getRandomClientHeaders();
        _lastSnapshotTime = now;
    }
    return _lastSnapshot;
}

const COMMON_HEADERS = new Proxy({}, {
    get(target, prop) {
        return getCachedSnapshot()[prop];
    },
    ownKeys() {
        return Object.keys(getCachedSnapshot());
    },
    getOwnPropertyDescriptor(target, prop) {
        const snap = getCachedSnapshot();
        if (prop in snap) {
            return { value: snap[prop], writable: true, enumerable: true, configurable: true };
        }
        return undefined;
    }
});

let SYNC_PROMISES = {};

/**
 * Tự động đồng bộ Cookie cho profile khi gặp lỗi 401.
 * Có cơ chế Dedup Promise: nếu 20 luồng cùng bị 401, chỉ mở duy nhất 1 cửa sổ Chrome đồng bộ,
 * tất cả các luồng còn lại sẽ chờ kết quả và dùng chung Cookie mới.
 */
async function autoRefreshProfileCookie(profileName) {
    if (!profileName) return { success: false, error: 'Thiếu tên Profile' };

    if (SYNC_PROMISES[profileName]) {
        logDebug(`⏳ [AutoSync:${profileName}] Đang có luồng khác đồng bộ Chrome, chờ kết quả chung...`);
        return await SYNC_PROMISES[profileName];
    }

    const syncPromise = (async () => {
        try {
            logDebug(`🔄 [AutoSync:${profileName}] Bị lỗi 401! Bắt đầu tự động mở Chrome đồng bộ lại Cookie...`);
            const { autoRefreshProfileCookie: realSync } = require('./profileManager');
            const res = await realSync(profileName);
            if (res && res.success) {
                logDebug(`✅ [AutoSync:${profileName}] Đồng bộ thành công! Làm mới session cache và tiếp tục tạo...`);
                clearAccountCache(profileName);
                return { success: true, account: res.account };
            } else {
                logDebug(`❌ [AutoSync:${profileName}] Đồng bộ thất bại: ${res ? res.error : 'Không rõ lỗi'}`);
                return { success: false, error: res ? res.error : 'Đồng bộ thất bại' };
            }
        } catch (e) {
            logDebug(`❌ [AutoSync:${profileName}] Ngoại lệ khi tự động đồng bộ: ${e.message}`);
            return { success: false, error: e.message };
        } finally {
            delete SYNC_PROMISES[profileName];
        }
    })();

    SYNC_PROMISES[profileName] = syncPromise;
    return await syncPromise;
}

let seleniumFetcherInstance = null;
let FLOW_SESSION_CACHE = {};
const FLOW_SESSION_PROMISES = {};
let FLOW_AUTO_REFRESHING = {};
let TOKEN_CACHE = {};
let SESSION_TOKEN = null;

function clearAccountCache(accountName) {
    if (!accountName) return;
    delete FLOW_SESSION_CACHE[accountName];
    delete FLOW_AUTO_REFRESHING[accountName];
    delete TOKEN_CACHE[accountName];
    clearAccountsCache();
}

function setSeleniumFetcher(fetcher) {
    seleniumFetcherInstance = fetcher;
}

function getSeleniumFetcher() {
    return seleniumFetcherInstance;
}

// ==========================================
// METRICS REALTIME (phục vụ debug hiệu năng khi chạy nhiều luồng)
// ==========================================
let _okCount = 0;
let _lastSuccessAt = Date.now();
let _inflightCount = 0;
let _inflightStartTime = 0;

const METRICS = {
    startedAt: Date.now(),
    get inflight() { return _inflightCount; },
    set inflight(val) {
        if (val > 0 && _inflightCount === 0) {
            _inflightStartTime = Date.now();
            _lastSuccessAt = Date.now();
        } else if (val <= 0) {
            _inflightStartTime = 0;
        }
        _inflightCount = val;
    },
    get inflightStartTime() { return _inflightStartTime; },
    set inflightStartTime(val) { _inflightStartTime = val; },
    inflightByAcc: {},
    get ok() { return _okCount; },
    set ok(val) {
        if (val > _okCount) require('./recoveryStatus').succeeded();
        _okCount = val;
        _lastSuccessAt = Date.now();
    },
    get lastSuccessAt() { return _lastSuccessAt; },
    set lastSuccessAt(val) { _lastSuccessAt = val; },
    fail: 0,
    cancelled: 0,
    captchaMsSum: 0, captchaCount: 0, captchaMsMax: 0,
    captchaNoTokenCount: 0, captchaSessionChangedCount: 0,
    rpcMsSum: 0, rpcCount: 0, rpcMsMax: 0,
    maxLagMs: 0,
    taskSeq: 0
};

async function getCaptchaTokenFromService(action = 'IMAGE_GENERATION', generationRetries = 0, accountName = null) {
    flowControl.assertRunning();
    if (accountName) await rpcGate.waitForCooldown(accountName);
    if (_captchaResetPromise) await flowControl.wait(() => _captchaResetPromise);
    if (seleniumFetcherInstance?._resetPromise) await flowControl.wait(() => seleniumFetcherInstance._resetPromise);
    const captchaGeneration = require('./captchaGeneration');
    const tokenGeneration = captchaGeneration.current();
    const t0 = Date.now();
    let token = '', source = 'none';
    if (!seleniumFetcherInstance || !seleniumFetcherInstance.isReady) {
        try {
            const browserService = require('./browserService');
            seleniumFetcherInstance = await flowControl.wait(() => browserService.ensureBrowser());
        } catch (e) {
            if (e.message === 'STOPPED_BY_USER') throw e;
            flowControl.assertRunning();
            logDebug(`[CAPTCHA] Tự khởi động Chrome thất bại: ${e.message}`);
        }
    }
    if (seleniumFetcherInstance?.isReady) {
        try {
            const t = await flowControl.wait(() => seleniumFetcherInstance.getCaptchaToken(action));
            if (t && t.length > 50) { token = t; source = 'selenium'; }
        } catch (e) {
            if (e.message === 'STOPPED_BY_USER') throw e;
            flowControl.assertRunning();
            logDebug(`Selenium fetch captcha error: ${e.message}`);
        }
    }
    flowControl.assertRunning();
    if (!token) {
        try {
            const res = await flowControl.wait(() => axios.get(`http://localhost:3001/get-token?action=${action}`, { timeout: 10000 }));
            if (res.data?.token?.length > 50) { token = res.data.token; source = 'port3001'; }
        } catch (e) { if (e.message === 'STOPPED_BY_USER') throw e; flowControl.assertRunning(); }
    }
    flowControl.assertRunning();
    const ms = Date.now() - t0;
    METRICS.captchaCount++; METRICS.captchaMsSum += ms;
    METRICS.captchaMsMax = Math.max(METRICS.captchaMsMax, ms);
    if (!token) METRICS.captchaNoTokenCount++;
    if (tokenGeneration !== captchaGeneration.current()) METRICS.captchaSessionChangedCount++;
    require('./jobDiagnostics').note('captcha-service', { action, elapsedMs: ms, source, success: !!token, sessionChanged: tokenGeneration !== captchaGeneration.current() });
    if (!token) logDebug(`⚠️ [CAPTCHA] KHÔNG lấy được token (${action}) sau ${ms}ms - Selenium ready=${!!seleniumFetcherInstance?.isReady}`);
    else if (ms > 3000) logDebug(`🐢 [CAPTCHA] Lấy token chậm: ${ms}ms (nguồn: ${source})`);
    if (tokenGeneration !== captchaGeneration.current() || _captchaResetPromise || seleniumFetcherInstance?._resetPromise) {
        if (generationRetries < 2) return getCaptchaTokenFromService(action, generationRetries + 1, accountName);
        const error = new Error('CAPTCHA_SESSION_CHANGED: Phiên captcha thay đổi trong khi lấy token');
        error.code = 'CAPTCHA_SESSION_CHANGED'; error.captchaGeneration = tokenGeneration;
        throw error;
    }
    if (token) captchaGeneration.tokenIssued(tokenGeneration);
    return token;
}

// Chống reset trùng lặp: nhiều luồng cùng lỗi chỉ reload Selenium 1 lần / 1s,
// các luồng còn lại chờ chung 1 promise
let _captchaResetPromise = null;
let _captchaLastReset = 0;
async function resetCaptchaService(force = false, failedGeneration, reason = 'error') {
    if (_captchaResetPromise) return flowControl.wait(() => _captchaResetPromise);
    const captchaGeneration = require('./captchaGeneration');
    if (failedGeneration !== undefined && failedGeneration !== captchaGeneration.current()) {
        logDebug(`[CAPTCHA] Bỏ qua lỗi phiên cũ ${failedGeneration}; phiên hiện tại ${captchaGeneration.current()}. Chỉ retry với token mới.`);
        return;
    }
    flowControl.assertRunning();
    if (reason !== 'manual' && _captchaLastReset && Date.now() - _captchaLastReset < 1000) return;
    _captchaResetPromise = (async () => {
        captchaGeneration.beginReset();
        logDebug(`♻️ [CAPTCHA] Reset Chrome: Xóa tất cả lịch sử data (Ctrl+H All Time) & F5 lại (lý do: ${reason})...`);
        if (seleniumFetcherInstance) {
            const reset = await flowControl.wait(() => seleniumFetcherInstance.clearAndReload(reason));
            flowControl.assertRunning();
            if (reset === false) throw new Error(`CAPTCHA_BROWSER_RESET_FAILED: ${seleniumFetcherInstance.lastError || 'Không khởi tạo được Chrome captcha mới'}`);
        }
        try {
            await axios.post('http://localhost:3001/reset', {}, { timeout: 3000 });
        } catch (e) {}
        _captchaLastReset = Date.now();
    })().finally(() => { _captchaResetPromise = null; });
    return _captchaResetPromise;
}

const RECENT_BACKEND_LOGS = [];
const LOG_TIME_FORMAT = new Intl.DateTimeFormat('vi-VN', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
let LOG_ID_COUNTER = 0;

// Ghi log file bất đồng bộ theo lô (mỗi 250ms) - không chặn event loop / UI
const LOG_FILE_PATH = path.join(WRITE_DIR, 'debug_log.txt');
let LOG_BUFFER = [];
let LOG_FLUSH_TIMER = null;
let LOG_CLEAR_EPOCH = 0;
const LOG_MAX_BYTES = 5 * 1024 * 1024;
function flushLogBuffer() {
    if (LOG_FLUSH_TIMER) clearTimeout(LOG_FLUSH_TIMER);
    LOG_FLUSH_TIMER = null;
    if (LOG_BUFFER.length === 0) return;
    const chunk = LOG_BUFFER.join('');
    const epoch = LOG_CLEAR_EPOCH;
    LOG_BUFFER = [];
    fs.stat(LOG_FILE_PATH, (err, st) => {
        if (epoch !== LOG_CLEAR_EPOCH) return;
        const overflow = !err && st && st.size > LOG_MAX_BYTES;
        const writer = overflow ? fs.writeFile : fs.appendFile;
        writer(LOG_FILE_PATH, chunk, 'utf8', () => {});
    });
}
process.on('exit', () => { try { if (LOG_BUFFER.length) fs.appendFileSync(LOG_FILE_PATH, LOG_BUFFER.join(''), 'utf8'); } catch (_) {} });

function logDebug(msg) {
    try {
        require('./jobDiagnostics').log(msg);
        require('./adminDebug').record(msg);
        const ts = new Date().toISOString().replace('T', ' ').substring(0, 19);
        LOG_BUFFER.push(`[${ts}] ${msg}\n`);
        if (!LOG_FLUSH_TIMER) LOG_FLUSH_TIMER = setTimeout(flushLogBuffer, 250);
        if (process.env.AVX_CONSOLE_LOG !== '0') console.log(`[LOG] ${msg}`);

        LOG_ID_COUNTER++;
        RECENT_BACKEND_LOGS.push({
            id: LOG_ID_COUNTER,
            time: LOG_TIME_FORMAT.format(new Date()),
            text: String(msg)
        });
        if (RECENT_BACKEND_LOGS.length > 300) {
            RECENT_BACKEND_LOGS.splice(0, RECENT_BACKEND_LOGS.length - 300);
        }
    } catch (e) {}
}

// Health monitor: đo độ trễ event loop + in thống kê mỗi 5s khi đang có luồng chạy + Watchdog tự động tắt mở lại Chrome nếu 1 phút không có job nào hoàn thành
let _healthStarted = false;
let _lastWatchdogRestartAt = 0;
const WATCHDOG_STAGNANT_MS = 60000; // 1 phút không có kết quả khi còn tác vụ đang chạy

function checkJobWatchdog() {
    if (METRICS.inflight <= 0) return;
    const now = Date.now();
    const activeSince = Math.max(METRICS.lastSuccessAt || 0, METRICS.inflightStartTime || 0);
    const stagnantMs = now - activeSince;

    // Không có kết quả trong 1 phút thì tắt/mở Chrome; các lần restart cách nhau tối thiểu 1 phút.
    if (stagnantMs >= WATCHDOG_STAGNANT_MS && (now - _lastWatchdogRestartAt) >= WATCHDOG_STAGNANT_MS) {
        const fetcher = getSeleniumFetcher();
        if (fetcher && !fetcher._resetPromise) {
            _lastWatchdogRestartAt = now;
            require('./recoveryStatus').watchdog();
            METRICS.lastSuccessAt = now;
            logDebug(`🚨 [WATCHDOG] Đã ${Math.round(stagnantMs / 1000)}s (ngưỡng 1 phút) không có video/ảnh nào hoàn tất trong khi có ${METRICS.inflight} tác vụ đang chạy! Tự động TẮT CHROME VÀ MỞ LẠI...`);
            if (typeof fetcher.restartPool === 'function') {
                fetcher.restartPool('watchdog_stagnant').catch(e => logDebug(`[WATCHDOG] Lỗi restart Chrome pool: ${e.message}`));
            } else if (typeof fetcher.restartBrowser === 'function') {
                fetcher.restartBrowser('watchdog_stagnant').catch(e => logDebug(`[WATCHDOG] Lỗi restart Chrome: ${e.message}`));
            } else if (typeof fetcher.clearAndReload === 'function') {
                fetcher.clearAndReload('watchdog_stagnant').catch(e => logDebug(`[WATCHDOG] Lỗi clearAndReload: ${e.message}`));
            }
        }
    }
}

function startHealthMonitor() {
    if (_healthStarted) return;
    _healthStarted = true;
    let last = Date.now();
    setInterval(() => {
        const now = Date.now();
        const lag = Math.max(0, now - last - 500);
        last = now;
        if (lag > METRICS.maxLagMs) METRICS.maxLagMs = lag;
        METRICS.currentLagMs = lag;
        if (lag > 400) logDebug(`🚨 [LAG] Event loop bị chặn ${lag}ms (có tác vụ đồng bộ nặng!)`);
    }, 500).unref();

    setInterval(() => {
        checkJobWatchdog();
        if (METRICS.inflight <= 0) return;
        const m = process.memoryUsage();
        const avgCap = METRICS.captchaCount ? Math.round(METRICS.captchaMsSum / METRICS.captchaCount) : 0;
        const avgRpc = METRICS.rpcCount ? Math.round(METRICS.rpcMsSum / METRICS.rpcCount) : 0;
        const perAcc = Object.entries(METRICS.inflightByAcc).filter(([, v]) => v > 0).map(([k, v]) => `${k}:${v}`).join(' ');
        logDebug(`📊 [STATS] đang chạy=${METRICS.inflight} (${perAcc}) | xong=${METRICS.ok} lỗi=${METRICS.fail} dừng=${METRICS.cancelled} | captcha tb=${avgCap}ms max=${METRICS.captchaMsMax}ms | rpc tb=${avgRpc}ms max=${METRICS.rpcMsMax}ms | lag max=${METRICS.maxLagMs}ms | RAM=${Math.round(m.rss / 1048576)}MB`);
        METRICS.maxLagMs = 0; METRICS.captchaMsMax = 0; METRICS.rpcMsMax = 0;
    }, 5000).unref();
}
startHealthMonitor();

function getRecentLogs(param = 100, isSince = false) {
    if (isSince) {
        return RECENT_BACKEND_LOGS.filter(l => l.id > param);
    }
    const limit = Math.max(1, param || 100);
    return RECENT_BACKEND_LOGS.slice(-limit);
}
function clearRecentLogs() { RECENT_BACKEND_LOGS.length = 0; LOG_BUFFER = []; LOG_CLEAR_EPOCH++; if (LOG_FLUSH_TIMER) clearTimeout(LOG_FLUSH_TIMER); LOG_FLUSH_TIMER = null; }

function naturalSort(array, keyAccessor = (x) => x) {
    const collator = new Intl.Collator(undefined, { numeric: true, sensitivity: 'base' });
    return array.slice().sort((a, b) => collator.compare(String(keyAccessor(a)), String(keyAccessor(b))));
}

const { AccountStore } = require('./accountStore');
let _ACCOUNTS_MIGRATED = false;
const sharedAccounts = new AccountStore(ACCOUNTS_FILE, (previous, current, external) => {
    if (!external) return;
    for (const name of new Set([...Object.keys(previous), ...Object.keys(current)])) {
        const before = previous[name], after = current[name];
        if (!after || !before || ['cookie', 'token', 'projectId', 'proxy', 'type'].some(field => before[field] !== after[field])) {
            delete FLOW_SESSION_CACHE[name];
            delete TOKEN_CACHE[name];
            // Không xóa promise đang chạy: tránh mở thêm một session trùng.
        }
    }
}, error => logDebug('Account store: ' + error.message));

function clearAccountsCache() {
    // get() kiểm tra file trên mỗi lần đọc; không bỏ các thay đổi local đang chờ ghi.
    sharedAccounts.signature = null;
}
function getAccounts() {
    if (!_ACCOUNTS_MIGRATED) {
        require('./profileIdentity').migrateAccounts(ACCOUNTS_FILE, path.join(DATA_DIR, 'profiles'));
        _ACCOUNTS_MIGRATED = true;
    }
    return sharedAccounts.get();
}
function saveAccounts(data, sync = false) {
    sharedAccounts.save(data, sync);
}
process.on('exit', () => { sharedAccounts.flush(); });

let _SETTINGS_CACHE = null;
function getSettings() {
    if (_SETTINGS_CACHE !== null) return _SETTINGS_CACHE;
    try {
        if (!fs.existsSync(SETTINGS_FILE)) {
            _SETTINGS_CACHE = { save_path: DEFAULT_DOWNLOAD_DIR };
            return _SETTINGS_CACHE;
        }
        const data = JSON.parse(fs.readFileSync(SETTINGS_FILE, 'utf8'));
        if (!data.save_path) data.save_path = DEFAULT_DOWNLOAD_DIR;
        _SETTINGS_CACHE = data;
        return _SETTINGS_CACHE;
    } catch (e) {
        return { save_path: DEFAULT_DOWNLOAD_DIR };
    }
}

function saveSettings(data) {
    _SETTINGS_CACHE = data;
    try {
        fs.writeFile(SETTINGS_FILE, JSON.stringify(data, null, 2), 'utf8', () => {});
    } catch (e) {
        logDebug(`Error saveSettings: ${e.message}`);
    }
}

function getAccountType(accountName) {
    const accs = getAccounts();
    if (accountName && accs[accountName]) {
        const val = accs[accountName];
        if (typeof val === 'object' && val.type) return val.type;
    }
    return "normal";
}

function getCookie(accountName) {
    const accs = getAccounts();
    if (accountName) {
        if (accs[accountName]) {
            const val = accs[accountName];
            if (typeof val === 'object') {
                if (val.cookie) return val.cookie;
                if (val.token && val.token.includes(';') && val.token.includes('=')) return val.token;
            } else if (typeof val === 'string' && val.includes(';') && val.includes('=')) {
                return val;
            }
            return null; // Profile tồn tại nhưng chưa có cookie, tuyệt đối không lấy chéo cookie.txt
        }
        return null;
    }
    // Fallback: read cookie.txt chỉ khi không truyền accountName cụ thể
    try {
        const cookiePath = path.join(WRITE_DIR, 'cookie.txt');
        if (fs.existsSync(cookiePath)) {
            const content = fs.readFileSync(cookiePath, 'utf8').trim();
            if (content.length > 20) return content;
        }
    } catch (e) {}

    return null;
}

async function fetchTokenFromCookie(cookie, accountName = "default") {
    const now = Date.now() / 1000;
    if (TOKEN_CACHE[accountName] && now < TOKEN_CACHE[accountName].expires) {
        return TOKEN_CACHE[accountName].token;
    }

    if (cookie.includes('SID=') || cookie.includes('SAPISID=') || cookie.includes('SSID=')) {
        try {
            const sess = await getFlowSession(accountName);
            if (sess && sess.at) {
                TOKEN_CACHE[accountName] = {
                    token: sess.at,
                    expires: now + 60 * 20
                };
                logDebug(`✅ Đã xác thực Flow Session từ Cookie thành công cho account: ${accountName}`);
                return sess.at;
            }
        } catch (e) {
            logDebug(`Xác thực Flow Cookie cho ${accountName} thất bại: ${e.message}`);
        }
    }

    try {
        const h = { ...COMMON_HEADERS, 'Cookie': cookie };
        const res = await axios.get('https://labs.google/fx/api/auth/session', { headers: h, timeout: 10000 });
        if (res.status === 200 && res.data) {
            const data = res.data;
            const tok = data.accessToken || data.access_token || data.token ||
                (data.session && (data.session.accessToken || data.session.access_token));
            if (tok) {
                TOKEN_CACHE[accountName] = {
                    token: tok,
                    expires: now + 60 * 30
                };
                logDebug(`✅ Vừa trích xuất Bearer Token thành công cho account: ${accountName}`);
                return tok;
            }
        }
    } catch (e) {
        logDebug(`Exception khi lấy mã Token từ Cookie: ${e.message}`);
    }

    return null;
}

function getToken(accountName) {
    const accs = getAccounts();
    let manualTok = null;
    if (accountName && accs[accountName]) {
        const val = accs[accountName];
        manualTok = typeof val === 'object' ? val.token : val;
    }

    if (manualTok && manualTok.includes('ya29.')) {
        return manualTok;
    }

    const cookie = getCookie(accountName);
    if (cookie) {
        if (TOKEN_CACHE[accountName] && (Date.now() / 1000) < TOKEN_CACHE[accountName].expires) {
            return TOKEN_CACHE[accountName].token;
        }
    }

    if (manualTok) return manualTok;
    return SESSION_TOKEN;
}

function getHeaders(token) {
    const headers = { ...COMMON_HEADERS };
    if (token) {
        headers['Authorization'] = `Bearer ${token}`;
    }
    headers['Content-Type'] = 'application/json';
    return headers;
}

// Bộ đệm ghi cookie (gộp nhiều response thành 1 lần ghi đĩa)
const PENDING_COOKIE_SAVE = {};
let COOKIE_SAVE_TIMER = null;
function flushPendingCookies() {
    COOKIE_SAVE_TIMER = null;
    const names = Object.keys(PENDING_COOKIE_SAVE);
    if (names.length === 0) return;
    try {
        const accs = getAccounts();
        let lastCookie = '';
        names.forEach(n => {
            const c = PENDING_COOKIE_SAVE[n];
            delete PENDING_COOKIE_SAVE[n];
            if (accs[n] && typeof accs[n] === 'object') {
                accs[n].cookie = c;
                lastCookie = c;
            }
        });
        saveAccounts(accs);
        if (lastCookie) fs.writeFile(path.join(WRITE_DIR, 'cookie.txt'), lastCookie, 'utf8', () => {});
        logDebug(`🔄 Đã lưu Cookie gia hạn cho account: ${names.join(', ')}`);
    } catch (e) {
        logDebug(`Lỗi flushPendingCookies: ${e.message}`);
    }
}

function syncCookiesFromResponse(accountName, response) {
    if (!response || !response.headers) return;
    const setCookie = response.headers['set-cookie'];
    if (!setCookie || !Array.isArray(setCookie)) return;

    try {
        const accs = getAccounts();
        if (!accs[accountName] || typeof accs[accountName] !== 'object') return;

        let currentCookie = PENDING_COOKIE_SAVE[accountName] || (FLOW_SESSION_CACHE[accountName] && FLOW_SESSION_CACHE[accountName].cookie) || accs[accountName].cookie || '';
        const cookieMap = {};
        if (currentCookie) {
            currentCookie.split(';').forEach(p => {
                const parts = p.trim().split('=');
                if (parts.length >= 2) cookieMap[parts[0].trim()] = parts.slice(1).join('=').trim();
            });
        }

        let hasNew = false;
        setCookie.forEach(cStr => {
            const firstPart = cStr.split(';')[0];
            const eqIdx = firstPart.indexOf('=');
            if (eqIdx > 0) {
                const k = firstPart.substring(0, eqIdx).trim();
                const v = firstPart.substring(eqIdx + 1).trim();
                if (k && v && cookieMap[k] !== v) {
                    cookieMap[k] = v;
                    hasNew = true;
                }
            }
        });

        if (hasNew) {
            const newCookieStr = Object.entries(cookieMap).map(([k, v]) => `${k}=${v}`).join('; ');

            // Cập nhật bộ nhớ NGAY (các luồng sau dùng cookie mới), còn ghi đĩa thì gộp lại
            if (FLOW_SESSION_CACHE[accountName]) {
                FLOW_SESSION_CACHE[accountName].cookie = newCookieStr;
            }
            PENDING_COOKIE_SAVE[accountName] = newCookieStr;
            if (!COOKIE_SAVE_TIMER) {
                COOKIE_SAVE_TIMER = setTimeout(flushPendingCookies, 1500);
            }
        }
    } catch (e) {
        logDebug(`Lỗi syncCookiesFromResponse: ${e.message}`);
    }
}

async function getFlowSession(accountName = null, allowAutoRefresh = true) {
    flowControl.assertRunning();
    const accs = getAccounts();
    if (!accountName) accountName = Object.keys(accs)[0] || "default";
    const now = Date.now() / 1000;
    if (FLOW_SESSION_CACHE[accountName] && now < FLOW_SESSION_CACHE[accountName].expires) {
        if (accs[accountName]?.projectId) FLOW_SESSION_CACHE[accountName].project_id = accs[accountName].projectId;
        return FLOW_SESSION_CACHE[accountName];
    }
    // Khi hàng chục worker của cùng một profile khởi động đồng thời, chỉ một
    // request tải trang Flow để dựng session; các worker còn lại chờ chung.
    const epoch = flowControl.getEpoch();
    const existing = FLOW_SESSION_PROMISES[accountName];
    if (existing?.epoch === epoch) return flowControl.wait(() => existing.promise);
    const promise = flowControl.run(() => _getFlowSessionInternal(accountName, allowAutoRefresh));
    const entry = { epoch, promise };
    FLOW_SESSION_PROMISES[accountName] = entry;
    try {
        return await flowControl.wait(() => promise);
    } finally {
        if (FLOW_SESSION_PROMISES[accountName] === entry) delete FLOW_SESSION_PROMISES[accountName];
    }
}

async function _getFlowSessionInternal(accountName = null, allowAutoRefresh = true) {
    const now = Date.now() / 1000;
    const accs = getAccounts();
    if (!accountName) {
        const keys = Object.keys(accs);
        accountName = keys.length > 0 ? keys[0] : "default";
    }

    if (FLOW_SESSION_CACHE[accountName] && now < FLOW_SESSION_CACHE[accountName].expires) {
        return FLOW_SESSION_CACHE[accountName];
    }

    let cookie = getCookie(accountName);
    if (!cookie) {
        throw new Error(`Tài khoản "${accountName}" chưa có Cookie. Vui lòng bấm "Mở Chrome" trong tab Cấu hình Profile để đăng nhập.`);
    }

    const cleanCookie = cookie.trim();
    const storedFsid = accs[accountName] && accs[accountName].fsid;
    const storedBl = accs[accountName] && accs[accountName].bl;
    const storedToken = accs[accountName] && accs[accountName].token;
    const userPrefix = (accs[accountName] && accs[accountName].userPrefix) || "";

    // Nếu profile đã có fsid và token từ Chrome DevTools, dùng trực tiếp session chuẩn
    if (storedFsid && storedToken) {
        let projectId = (accs[accountName] && accs[accountName].projectId) || "";
        if (projectId === "4fa70453-5c2f-41da-937f-e1e5aae80c27") projectId = "";
        const sessionData = {
            cookie: cleanCookie,
            at: storedToken,
            f_sid: storedFsid,
            bl: storedBl || "boq_labs-ai-sandbox-frontend_20261002.00_p0",
            project_id: projectId,
            userPrefix: userPrefix,
            expires: now + 60 * 60 * 24
        };
        FLOW_SESSION_CACHE[accountName] = sessionData;
        logDebug(`✅ Dùng Flow Session trực tiếp từ profile "${accountName}" (fsid: ${storedFsid.substring(0, 10)}..., prefix: "${userPrefix}")`);
        return sessionData;
    }

    const headers = {
        ...getRandomClientHeaders(accountName),
        'Cookie': cleanCookie,
        'Origin': FLOW_BASE_URL,
        'Referer': `${FLOW_BASE_URL}${userPrefix}/`
    };

    try {
        const fetchUrl = `${FLOW_BASE_URL}${userPrefix}/?pli=1`;
        const res = await axios.get(fetchUrl, {
            headers,
            maxRedirects: 5,
            validateStatus: (s) => s >= 200 && s < 400,
            httpsAgent: getAgentForAccount(accountName)
        });

        flowControl.assertRunning();
        syncCookiesFromResponse(accountName, res);

        const isRedirectedToLogin = [301, 302, 303, 307].includes(res.status) && (res.headers.location || '').includes('accounts.google.com');

        const html = typeof res.data === 'string' ? res.data : JSON.stringify(res.data);
        const atMatch = html.match(/"SNlM0e":\s*"([^"]+)"/) || html.match(/"SNlM0e":"([^"]+)"/);
        const fsidMatch = html.match(/"FdrFJe":\s*"([^"]+)"/) || html.match(/"FdrFJe":"([^"]+)"/);
        const blMatch = html.match(/"cfb2h":\s*"([^"]+)"/) || html.match(/"cfb2h":"([^"]+)"/);
        const projMatch = html.match(/href="https:\/\/flow\.google\.com\/project\/([a-zA-Z0-9-]+)/);

        const atToken = (atMatch && atMatch[1]) || (accs[accountName] && accs[accountName].token);

        if (isRedirectedToLogin || !atToken) {
            delete FLOW_SESSION_CACHE[accountName];
            delete TOKEN_CACHE[accountName];
            if (!allowAutoRefresh) {
                throw new Error(`Token het han hoac khong hop le (401) cho account [${accountName}]`);
            }
            logDebug(`\n🔄 [FlowSession] Cookie của account "${accountName}" đã hết hạn. Đang tự động mở Chrome lấy lại Cookie...`);
            const refRes = await autoRefreshProfileCookie(accountName);
            if (refRes && refRes.success) {
                flowControl.assertRunning();
                return await _getFlowSessionInternal(accountName, false);
            }
            throw new Error(`Token het han hoac khong hop le (401) cho account [${accountName}]: ${refRes ? refRes.error : 'Không rõ lỗi'}`);
        }

        const fsid = fsidMatch ? fsidMatch[1] : "";

        // Parse bl token với nhiều pattern hơn - bl là server build label, thay đổi mỗi khi Google deploy
        let bl = "";
        const blPatterns = [
            /"cfb2h":\s*"([^"]+)"/,
            /"cfb2h":"([^"]+)"/,
            /"WIZ_global_data"[^}]*"cfb2h":\s*"([^"]+)"/,
            /\\"cfb2h\\":\\"([^\\]+)\\"/,
            /boq_[a-z0-9_-]+-frontend_\d+\.\d+_p\d+/i
        ];
        for (const pat of blPatterns) {
            const m = html.match(pat);
            if (m && m[1]) { bl = m[1]; break; }
            if (m && m[0] && pat.source.includes('boq_')) { bl = m[0]; break; }
        }

        if (!bl) {
            // Fallback: thử lấy từ WIZ_global_data JSON block
            const wizMatch = html.match(/WIZ_global_data\s*=\s*(\{[^<]{0,4000}\})/);
            if (wizMatch) {
                try {
                    const wizStr = wizMatch[1].replace(/\\x([0-9a-f]{2})/gi, (_, h) => String.fromCharCode(parseInt(h, 16)));
                    const wizObj = JSON.parse(wizStr);
                    bl = wizObj.cfb2h || bl;
                } catch (e) {}
            }
        }

        if (!bl) {
            // Last resort hardcode (sẽ cập nhật thủ công khi cần)
            bl = "boq_labs-ai-sandbox-frontend_20261004.00_p0";
            logDebug(`⚠️ [FlowSession:${accountName}] Không lấy được bl token từ HTML! Dùng fallback: ${bl}`);
        } else {
            logDebug(`✅ [FlowSession:${accountName}] bl token: ${bl}`);
        }

        let projectId = (accs[accountName] && accs[accountName].projectId) || (projMatch ? projMatch[1] : null);
        if (projectId === "4fa70453-5c2f-41da-937f-e1e5aae80c27") projectId = null;

        const sessionData = {
            cookie: cleanCookie,
            at: atToken,
            f_sid: fsid,
            bl: bl,
            project_id: projectId || "",
            userPrefix: userPrefix,
            expires: now + 60 * 20
        };

        FLOW_SESSION_CACHE[accountName] = sessionData;
        logDebug(`✅ Đã khởi tạo Flow Session cho account: ${accountName} (proj: ${projectId || 'tự sinh khi tạo'}, f_sid: ${fsid ? fsid.substring(0,12) + '...' : 'n/a'}, userPrefix: "${userPrefix}")`);
        return sessionData;
    } catch (e) {
        flowControl.assertRunning();
        delete FLOW_SESSION_CACHE[accountName];
        logDebug(`Exception getFlowSession (${accountName}): ${e.message}`);
        throw e;
    }
}

/**
 * Tự động tạo một Project mới tinh trên Google Flow cho tài khoản bằng RPC jHPbke.
 * Các lời gọi đồng thời dùng chung một RPC; lỗi từ chối sinh video không tạo project ở đây.
 */
const FLOW_PROJECT_PROMISES = new Map();
async function createFlowProject(accountName, session = null) {
    flowControl.assertRunning();
    const epoch = flowControl.getEpoch();
    let entry = FLOW_PROJECT_PROMISES.get(accountName);
    if (!entry || entry.epoch !== epoch) {
        entry = { epoch, promise: flowControl.run(() => _createFlowProject(accountName, session)) };
        FLOW_PROJECT_PROMISES.set(accountName, entry);
        entry.promise.finally(() => { if (FLOW_PROJECT_PROMISES.get(accountName) === entry) FLOW_PROJECT_PROMISES.delete(accountName); }).catch(() => {});
    }
    return flowControl.wait(() => entry.promise);
}
async function _createFlowProject(accountName, session = null) {
    try {
        const sess = session || await getFlowSession(accountName);
        if (!sess || !sess.at) return null;

        const userPrefix = sess.userPrefix || "";
        const baseUrl = `${FLOW_BASE_URL}${userPrefix}`;
        const sourcePath = `${userPrefix}/`;
        const reqId = Math.floor(Math.random() * 9000000) + 1000000;
        const url = `${baseUrl}/_/AiSandboxAngularFrontend/data/batchexecute?rpcids=jHPbke&source-path=${encodeURIComponent(sourcePath)}&bl=${sess.bl}&f.sid=${sess.f_sid}&hl=vi&_reqid=${reqId}&rt=c`;

        const title = "Project " + new Date().toISOString().replace(/T/, ' ').slice(0, 16);
        const innerParams = JSON.stringify(["projects/*", [null, [title]], [null, 22]]);
        const freqData = JSON.stringify([[["jHPbke", innerParams, null, "generic"]]]);
        const postBody = `f.req=${encodeURIComponent(freqData)}&at=${encodeURIComponent(sess.at)}&`;

        const headers = {
            ...getRandomClientHeaders(accountName),
            'Content-Type': 'application/x-www-form-urlencoded;charset=utf-8',
            'X-Same-Domain': '1',
            'Cookie': sess.cookie,
            'Origin': FLOW_BASE_URL,
            'Referer': sess.project_id ? `${baseUrl}/project/${sess.project_id}` : `${baseUrl}/`
        };

        const res = await axios.post(url, postBody, { headers, timeout: 30000, httpsAgent: getAgentForAccount(accountName) });
        flowControl.assertRunning();
        syncCookiesFromResponse(accountName, res);

        const text = typeof res.data === 'string' ? res.data : JSON.stringify(res.data);
        const match = text.match(/\["wrb\.fr","jHPbke","\[\\"([a-f0-9-]+)\\"/);
        let newProjId = match ? match[1] : null;

        if (!newProjId) {
            const uuidMatch = text.match(/([a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12})/);
            if (uuidMatch) newProjId = uuidMatch[1];
        }

        if (newProjId && newProjId.length >= 32) {
            logDebug(`✨ [CreateProject:${accountName}] Đã tự động tạo mới Project ID: ${newProjId}`);
            sess.project_id = newProjId;
            const accs = getAccounts();
            if (accs[accountName]) {
                const previousProjectId = accs[accountName].projectId;
                accs[accountName].projectId = newProjId;
                accs[accountName].projectResultCount = 0;
                let history = accs[accountName].projects || [];
                if (previousProjectId && !history.some(p => p.id === previousProjectId)) history.push({ id: previousProjectId, title: 'Project trước đây', createdAt: null });
                if (!history.some(p => p.id === newProjId)) history.push({ id: newProjId, title, createdAt: new Date().toISOString() });
                if (history.length > 20) history = history.slice(-20);
                accs[accountName].projects = history;
                saveAccounts(accs);
            }
            return newProjId;
        } else {
            logDebug(`⚠️ [CreateProject:${accountName}] Không parse được Project ID từ response: ${text.substring(0, 200)}`);
        }
    } catch (e) {
        flowControl.assertRunning();
        if (e.message === 'STOPPED_BY_USER') throw e;
        const errStatus = e.response?.status;
        if ((errStatus === 401 || errStatus === 403) && !session?._didRefresh) {
            logDebug(`🔄 [CreateProject:${accountName}] Gặp lỗi ${errStatus}! Tự động đồng bộ cookie mới từ Profile Chrome...`);
            try {
                const refreshed = await autoRefreshProfileCookie(accountName);
                if (refreshed?.success) {
                    const freshSess = await getFlowSession(accountName);
                    freshSess._didRefresh = true;
                    return await _createFlowProject(accountName, freshSess);
                }
            } catch (_) {}
        }
        logDebug(`⚠️ [CreateProject:${accountName}] Lỗi khi gọi RPC jHPbke tạo project mới: ${e.message}`);
    }
    return null;
}

const MAX_PROJECT_RESULTS = 100;

async function ensureProjectForAccount(accountName, session = null) {
    const accs = getAccounts();
    const acc = accs[accountName];
    const sess = session || await getFlowSession(accountName);
    let projectId = (acc && acc.projectId) || (sess && sess.project_id) || "";
    const resultCount = (acc && acc.projectResultCount) || 0;

    if (!projectId || resultCount >= MAX_PROJECT_RESULTS) {
        if (resultCount >= MAX_PROJECT_RESULTS) {
            logDebug(`🔄 [ProjectLimit:${accountName}] Project "${projectId}" đã đạt ${resultCount}/${MAX_PROJECT_RESULTS} kết quả (đạt mốc an toàn). Tự động tạo Project mới qua RPC jHPbke để chống chặn...`);
        }
        const newProjId = await createFlowProject(accountName, sess);
        if (newProjId) {
            projectId = newProjId;
            if (sess) sess.project_id = newProjId;
            const freshAccs = getAccounts();
            if (freshAccs[accountName]) {
                freshAccs[accountName].projectId = newProjId;
                freshAccs[accountName].projectResultCount = 0;
                saveAccounts(freshAccs);
            }
            logDebug(`✅ [ProjectLimit:${accountName}] Đã chuyển sang Project ID mới: "${newProjId}" (0/${MAX_PROJECT_RESULTS})`);
        }
    }
    return projectId;
}

function recordProjectResultSuccess(accountName, count = 1) {
    try {
        const accs = getAccounts();
        if (accs[accountName]) {
            const current = (accs[accountName].projectResultCount || 0) + count;
            accs[accountName].projectResultCount = current;
            saveAccounts(accs);
            logDebug(`📈 [ProjectCount:${accountName}] Project "${accs[accountName].projectId}": ${current}/${MAX_PROJECT_RESULTS} kết quả`);
        }
    } catch (_) {}
}

const SUBMISSION_RPCS = new Set(['maseQ', 'ogiZ0b', 'SPrCad', 'p0UkFb', 'nprQif', 'eb1hJf', 'jIps6', 'MZZa6b', 'YhhmEf', 'fZytfe']);
async function executeFlowRpc(accountName, rpcid, innerParamsStr, projectId = null, _retryCount = 0, allowAutoRefresh = true) {
    flowControl.assertRunning();
    const submission = SUBMISSION_RPCS.has(rpcid);
    const captcha = require('./captchaGeneration');
    let token = captcha.tokenState();
    let resolvedParams = innerParamsStr;
    if (submission) {
        await rpcGate.beforeSend(accountName, ['maseQ', 'ogiZ0b', 'SPrCad'].includes(rpcid) ? 'image' : 'video');
        flowControl.assertRunning();
        if (typeof innerParamsStr === 'function') {
            const action = ['maseQ', 'ogiZ0b', 'SPrCad'].includes(rpcid) ? 'IMAGE_GENERATION' : 'VIDEO_GENERATION';
            const freshToken = await getCaptchaTokenFromService(action, 0, accountName);
            if (!freshToken) {
                const captchaErr = new Error(`RECAPTCHA_TOKEN_EMPTY: Không lấy được token ${action}`);
                captchaErr.retryable = true;
                logDebug(`⚠️ [RPC ${rpcid}][${accountName}] Token Captcha rỗng -> Xóa tất cả lịch sử data & F5 lại Chrome...`);
                resetCaptchaService(false, undefined, 'captcha_empty').catch(() => {});
                throw captchaErr;
            }
            resolvedParams = await innerParamsStr(freshToken);
            token = captcha.tokenState();
        } else if (token?.issuedAt && (token.generation !== captcha.current() || Date.now() - token.issuedAt > 45000)) {
            const error = new Error('CAPTCHA_TOKEN_STALE: Lấy token mới trước khi gửi RPC');
            error.code = 'CAPTCHA_TOKEN_STALE'; error.retryable = true;
            throw error;
        }
    }
    if (typeof resolvedParams !== 'string') {
        const error = new Error(`FLOW_RPC_UNRESOLVED_PARAMS: RPC ${rpcid} chưa dựng payload JSON hợp lệ; đã chặn trước khi gửi Google`);
        error.code = 'FLOW_RPC_UNRESOLVED_PARAMS'; error.permanent = true; error.retryable = false;
        throw error;
    }
    const session = await getFlowSession(accountName, submission ? false : allowAutoRefresh);
    let projId = projectId || session.project_id;
    if (!projId || projId === '4fa70453-5c2f-41da-937f-e1e5aae80c27') {
        projId = (await createFlowProject(accountName, session)) || session.project_id || '';
    }
    flowControl.assertRunning();
    const userPrefix = session.userPrefix || '', baseUrl = `${FLOW_BASE_URL}${userPrefix}`;
    const sourcePath = `${userPrefix}${projId ? `/project/${projId}` : '/'}`;
    const clientHeaders = getRandomClientHeaders(accountName);
    const langCode = (clientHeaders['Accept-Language'] || '').toLowerCase().startsWith('en') ? 'en' : 'vi';
    const reqId = Math.floor(Math.random() * 9000000) + 1000000;
    const url = `${baseUrl}/_/AiSandboxAngularFrontend/data/batchexecute?rpcids=${rpcid}&source-path=${encodeURIComponent(sourcePath)}&bl=${session.bl}&f.sid=${session.f_sid}&hl=${langCode}&_reqid=${reqId}&rt=c`;
    const freqData = JSON.stringify([[[rpcid, resolvedParams, null, 'generic']]]);
    const postBody = `f.req=${encodeURIComponent(freqData)}&at=${encodeURIComponent(session.at)}&`;
    const headers = { ...clientHeaders, 'Content-Type': 'application/x-www-form-urlencoded;charset=utf-8',
        'X-Same-Domain': '1', Cookie: session.cookie, Origin: FLOW_BASE_URL, Referer: `${baseUrl}${projId ? `/project/${projId}` : '/'}` };
    const refuse = error => {
        error.retryable = true;
        error.cooldownMs = rpcGate.refused(accountName, token?.generation ?? captcha.current());
        error.cooldownRecorded = true;
        return error;
    };
    let res;
    const started = Date.now();
    try {
        res = await flowControl.wait(() => axios.post(url, postBody, { headers, timeout: 120000, httpsAgent: getAgentForAccount(accountName) }));
    } catch (error) {
        flowControl.assertRunning();
        const status = require('./flowError').status(error);
        if (status === 429) refuse(error);
        if (status === 401 || status === 403) {
            clearAccountCache(accountName);
            if (!submission && allowAutoRefresh && _retryCount < 1) {
                const refreshed = await flowControl.wait(() => autoRefreshProfileCookie(accountName));
                if (refreshed?.success) return executeFlowRpc(accountName, rpcid, innerParamsStr, projectId, 1, false);
            }
        }
        if (status === 403) refuse(error);
        throw error;
    } finally {
        const elapsed = Date.now() - started;
        METRICS.rpcCount++; METRICS.rpcMsSum += elapsed;
        METRICS.rpcMsMax = Math.max(METRICS.rpcMsMax, elapsed);
    }
    flowControl.assertRunning();
    syncCookiesFromResponse(accountName, res);
    const text = typeof res.data === 'string' ? res.data : JSON.stringify(res.data);
    if (res.status === 401 || /\[\s*\[\s*"er"\s*,\s*null\s*,\s*null\s*,\s*null\s*,\s*null\s*,\s*401\b/.test(text)) {
        clearAccountCache(accountName);
        if (!submission && allowAutoRefresh && _retryCount < 1) {
            const refreshed = await flowControl.wait(() => autoRefreshProfileCookie(accountName));
            if (refreshed?.success) return executeFlowRpc(accountName, rpcid, innerParamsStr, projectId, 1, false);
        }
        const error = new Error(`Token hết hạn hoặc không hợp lệ (401) cho account [${accountName}]`);
        error.code = 401; error.permanent = !allowAutoRefresh;
        error.googleResponse = { rpc: rpcid, status: res.status, data: res.data };
        throw error;
    }

    // batchexecute may return a framework-level error chunk while HTTP remains 200:
    // [["e",4,null,null,...]]. This is a transient RPC rejection (usually captcha,
    // session pressure or rate limiting), not proof that the cookie is invalid.
    const parsedRpc = require('./flowRpcResponse').readRpc(text, rpcid);
    if (parsedRpc.hasResult) { if (submission) rpcGate.succeeded(accountName); return parsedRpc.payload; }

    if (text.includes('PUBLIC_ERROR_')) {
        const code = text.match(/PUBLIC_ERROR_[A-Z_]+/)?.[0] || 'PUBLIC_ERROR';
        const error = new Error(`Google Flow Error: ${code}`);
        error.code = code;
        error.googleResponse = { rpc: rpcid, status: res.status, data: res.data };
        if (code === 'PUBLIC_ERROR_UNUSUAL_ACTIVITY') {
            require('./recoveryStatus').unusual();
            logDebug(`🚨 [RPC ${rpcid}][${accountName}] Google phát hiện UNUSUAL_ACTIVITY -> Xóa tất cả lịch sử data (Ctrl+H All Time) & F5 lại Chrome ngay...`);
            resetCaptchaService(false, undefined, 'unusual_activity').catch(() => {});
        }
        if (require('./flowError').kind(error) === 'busy') refuse(error);
        if (code.includes('DAILY_QUOTA_REACHED')) error.permanent = true;
        logDebug(`🚨 [RPC ${rpcid}][${accountName}] Google trả lỗi: ${code}; nghỉ chung account ${error.cooldownMs || 0}ms`);
        throw error;
    }

    if (parsedRpc.nullResult && parsedRpc.envelopeCode !== undefined) {
        const rpcErrorCode = parsedRpc.envelopeCode;
        logDebug(`⚠️ [RPC ${rpcid}][${accountName}] Google trả envelope e,${rpcErrorCode}; response preview: ${text.substring(0, 400).replace(/\r?\n/g, ' ')}`);
        const rpcError = new Error(`FLOW_RPC_E_${rpcErrorCode}: Google Flow trả envelope e,${rpcErrorCode} cho RPC ${rpcid}`);
        rpcError.code = `FLOW_RPC_E_${rpcErrorCode}`;
        rpcError.retryable = true;
        rpcError.googleResponse = { rpc: rpcid, status: res.status, envelopeCode: Number(rpcErrorCode), data: res.data };
        refuse(rpcError);
        throw rpcError;
    }

    const lines = text.trim().split('\n');
    for (let line of lines) {
        line = line.trim();
        if (!line || !isNaN(Number(line)) || line === ")]}'") continue;
        try {
            const parsedChunk = JSON.parse(line);
            if (Array.isArray(parsedChunk)) {
                for (const item of parsedChunk) {
                    if (Array.isArray(item) && item.length >= 3 && item[0] === "wrb.fr" && item[1] === rpcid) {
                        const innerStr = item[2];
                        if (innerStr) {
                            try { return JSON.parse(innerStr); } catch (e) { return innerStr; }
                        }
                    }
                }
            }
        } catch (e) {}
    }

    const pattern = new RegExp(`\\["wrb\\.fr",\\s*"${rpcid}",\\s*"(.*?)(?<!\\\\)"\\s*,\\s*null`, 's');
    const match = text.match(pattern);
    if (match) {
        try {
            const unescaped = JSON.parse(`"${match[1]}"`);
            return JSON.parse(unescaped);
        } catch (e) {
            return match[1];
        }
    }
    return text;
}

async function getCreditStatusLogic(accountOrToken, forceFresh = false, strict = false) {
    const accs = getAccounts();
    if (strict && !accs[accountOrToken]) throw new Error('Profile không tồn tại: ' + accountOrToken);
    let accountName = accountOrToken && accs[accountOrToken] ? accountOrToken : (Object.keys(accs)[0] || "default");
    const cookie = getCookie(accountName);
    if (!cookie) {
        if (strict) {
            const noCookieError = new Error(`Cookie hết hạn hoặc chưa đăng nhập (401) cho account [${accountName}]`);
            noCookieError.code = 'COOKIE_MISSING';
            throw noCookieError;
        }
        return { credits: (accs[accountName] && accs[accountName].credits) || 0 };
    }
    if (forceFresh) {
        delete FLOW_SESSION_CACHE[accountName];
        delete TOKEN_CACHE[accountName];
    }
    try {
        // Kiểm tra lúc khởi động chỉ đọc trạng thái, không tự mở hàng loạt cửa sổ Chrome.
        const parsed = await executeFlowRpc(accountName, "nzlxg", "[]", null, 0, !strict);
        if (Array.isArray(parsed) && parsed.length > 0) {
            const credits = parseInt(parsed[0], 10) || 0;
            logDebug(`✅ Credit của ${accountName}: ${credits}`);
            const freshAccs = getAccounts();
            if (freshAccs[accountName] && freshAccs[accountName].credits !== credits) {
                freshAccs[accountName].credits = credits;
                saveAccounts(freshAccs);
            }
            return { credits };
        }
        if (strict) throw new Error(`Không đọc được credit từ Google Flow cho account [${accountName}]`);
        return { credits: (accs[accountName] && accs[accountName].credits) || 0 };
    } catch (e) {
        logDebug(`getCreditStatusLogic error (${accountName}): ${e.message}`);
        if (strict) throw e;
        return { credits: (accs[accountName] && accs[accountName].credits) || 0 };
    }
}

function sanitizeMediaId(idStr) {
    if (!idStr || typeof idStr !== 'string') return idStr;

    // Check Base64 Opaque Token
    if (idStr.length > 100 && !idStr.substring(0, 50).includes('-')) {
        try {
            const padding = 4 - (idStr.length % 4);
            const padded = idStr + '='.repeat(padding === 4 ? 0 : padding);
            const dec = Buffer.from(padded.replace(/-/g, '+').replace(/_/g, '/'), 'base64').toString('latin1');
            const uuids = dec.toLowerCase().match(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g);
            if (uuids && uuids.length > 0) return uuids[uuids.length - 1];
        } catch (e) {}
    }

    const matches = idStr.toLowerCase().match(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g);
    if (matches && matches.length > 0) return matches[matches.length - 1];

    return idStr;
}

function decodeGoogleOpaqueToken(token) {
    try {
        const padding = 4 - (token.length % 4);
        const padded = token + '='.repeat(padding === 4 ? 0 : padding);
        const dec = Buffer.from(padded.replace(/-/g, '+').replace(/_/g, '/'), 'base64').toString('latin1');
        const uuids = dec.toLowerCase().match(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g);
        if (uuids && uuids.length >= 2) return [uuids[0], uuids[1]];
    } catch (e) {}
    return [null, null];
}

function safeGetVideoUrl(op) {
    if (!op || typeof op !== 'object') return null;
    const paths = [
        o => o.metadata?.video?.fifeUrl,
        o => o.response?.result?.video?.fifeUrl,
        o => o.operation?.metadata?.video?.fifeUrl,
        o => o.video?.generatedVideo?.fifeUrl,
        o => o.video?.fifeUrl,
        o => o.video?.generatedVideo?.encodedVideoUrl,
        o => o.mediaMetadata?.video?.fifeUrl
    ];
    for (const p of paths) {
        try {
            const url = p(op);
            if (url) return url;
        } catch (e) {}
    }

    const name = op.name || op.mediaGenerationId || (op.operation && op.operation.name);
    if (name) {
        const cleanName = sanitizeMediaId(name);
        if (cleanName) {
            return `https://labs.google/fx/api/trpc/media.getMediaUrlRedirect?name=${cleanName}`;
        }
    }
    return null;
}

async function resolveLabsRedirect(redirectUrl, accountName) {
    const cookie = getCookie(accountName);
    const token = getToken(accountName);
    if (!cookie && !token) return null;

    try {
        const headers = { ...COMMON_HEADERS };
        if (cookie) {
            headers['Cookie'] = cookie;
            headers['X-TRPC-Source'] = 'web';
        } else if (token) {
            headers['Authorization'] = `Bearer ${token}`;
        }

        const res = await axios.get(redirectUrl, {
            headers,
            maxRedirects: 0,
            validateStatus: s => s >= 200 && s < 400,
            timeout: 30000
        });

        if ([301, 302, 307, 308].includes(res.status)) {
            const loc = res.headers.location;
            if (loc) return loc;
        } else if (res.status === 200 && res.data) {
            const jsonStr = typeof res.data === 'string' ? res.data : JSON.stringify(res.data);
            const m = jsonStr.match(/https:\/\/[^"'\s\\]+storage\.googleapis\.com[^"'\s\\]+/);
            if (m) return m[0];
        }
    } catch (e) {
        logDebug(`resolveLabsRedirect error: ${e.message}`);
    }
    return null;
}

async function downloadVideoToLocal(url, token, accountName) {
    const filepath = path.join(TEMP_VIDEO_DIR, `v_${uuidv4().substring(0, 10)}.mp4`);
    let targetUrl = url;

    if (url.includes('labs.google')) {
        const signedUrl = await resolveLabsRedirect(url, accountName);
        if (signedUrl) targetUrl = signedUrl;
    }

    const headers = { ...COMMON_HEADERS };
    if (!targetUrl.includes('storage.googleapis.com')) {
        const cookie = getCookie(accountName);
        if (cookie) {
            headers['Cookie'] = cookie;
            if (targetUrl.includes('labs.google')) headers['X-TRPC-Source'] = 'web';
        } else if (token) {
            headers['Authorization'] = `Bearer ${token}`;
        }
    }

    try {
        const response = await axios({
            method: 'GET',
            url: targetUrl,
            headers,
            responseType: 'stream',
            timeout: 60000
        });

        const writer = fs.createWriteStream(filepath);
        response.data.pipe(writer);

        return new Promise((resolve, reject) => {
            writer.on('finish', () => {
                if (fs.existsSync(filepath) && fs.statSync(filepath).size > 1000) {
                    logDebug(`✅ Video downloaded locally: ${filepath}`);
                    resolve(filepath);
                } else {
                    if (fs.existsSync(filepath)) fs.unlinkSync(filepath);
                    resolve(null);
                }
            });
            writer.on('error', err => {
                if (fs.existsSync(filepath)) fs.unlinkSync(filepath);
                resolve(null);
            });
        });
    } catch (e) {
        logDebug(`downloadVideoToLocal error: ${e.message}`);
        return null;
    }
}

async function resolveVideoUrl(url, token, accName) {
    if (url && url.includes('labs.google')) {
        const signedUrl = await resolveLabsRedirect(url, accName);
        if (signedUrl) {
            return [`/video-proxy?url=${encodeURIComponent(signedUrl)}&a=${accName}`, signedUrl];
        }

        const localPath = await downloadVideoToLocal(url, token, accName);
        if (localPath) {
            return [`/video-file?path=${encodeURIComponent(localPath)}`, localPath];
        }

        const proxyLink = `/video-proxy?url=${encodeURIComponent(url)}&a=${accName}`;
        return [proxyLink, proxyLink];
    }

    if (url) {
        return [`/video-proxy?url=${encodeURIComponent(url)}&a=${accName}`, url];
    }
    return [null, null];
}

async function processImageForUpload(base64Str) {
    return require('./imageInput').processImageForUpload(base64Str);
}

function imageFileToBase64(filepath) {
    try {
        const data = fs.readFileSync(filepath);
        return data.toString('base64');
    } catch (e) {
        throw new Error(`Lỗi đọc file ảnh ${filepath}: ${e.message}`);
    }
}

module.exports = {
    BASE_DIR, WRITE_DIR, DATA_DIR, USER_DIR, DEFAULT_DOWNLOAD_DIR, TEMP_VIDEO_DIR,
    ACCOUNTS_FILE, SETTINGS_FILE,
    COMMON_HEADERS, getRandomClientHeaders, FLOW_BASE_URL, FLOW_BATCHEXECUTE_URL, VIDEO_API_HOST, UPLOAD_API_URL,
    setSeleniumFetcher, getSeleniumFetcher, getCaptchaTokenFromService, resetCaptchaService,
    logDebug, naturalSort, clearRecentLogs,
    getAccounts, saveAccounts, getSettings, saveSettings, clearAccountCache, clearAccountsCache,
    getAccountType, getCookie, getToken, fetchTokenFromCookie, getHeaders,
    syncCookiesFromResponse, getFlowSession, createFlowProject, executeFlowRpc, getCreditStatusLogic, autoRefreshProfileCookie,
    ensureProjectForAccount, recordProjectResultSuccess,
    sanitizeMediaId, decodeGoogleOpaqueToken, safeGetVideoUrl,
    resolveLabsRedirect, downloadVideoToLocal, resolveVideoUrl,
    processImageForUpload, imageFileToBase64,
    getRecentLogs, METRICS,
    parseProxyString, getAgentForAccount, clearProxyAgentCache,
    checkJobWatchdog
};
