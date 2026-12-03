// profileManager.js - Quản lý Profile Chrome, Auto Login Google & Đồng bộ Cookie Google Flow
const { spawn, execSync } = require('child_process');
const http = require('http');
const path = require('path');
const fs = require('fs');
const net = require('net');
const crypto = require('crypto');
const axios = require('axios');
const WebSocket = require('ws');

const WRITE_DIR = require('./appPaths').WRITE_DIR;
const DATA_DIR = path.join(WRITE_DIR, 'data');
const USER_DIR = path.join(DATA_DIR, 'default_user');
const PROFILES_DIR = path.join(DATA_DIR, 'profiles');
const activeBrowserPorts = new Map();
const ACCOUNTS_FILE = path.join(USER_DIR, 'accounts.json');

// Đảm bảo các thư mục cần thiết tồn tại
[DATA_DIR, USER_DIR, PROFILES_DIR].forEach(dir => {
    if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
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

// TOTP (Google Authenticator 2FA) Generator thuần JavaScript
function base32Decode(base32) {
    const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
    const cleaned = String(base32).replace(/[\s=-]/g, '').toUpperCase();
    let bits = '';
    for (let i = 0; i < cleaned.length; i++) {
        const val = alphabet.indexOf(cleaned[i]);
        if (val === -1) continue;
        bits += val.toString(2).padStart(5, '0');
    }
    const bytes = [];
    for (let i = 0; i + 8 <= bits.length; i += 8) {
        bytes.push(parseInt(bits.substring(i, i + 8), 2));
    }
    return Buffer.from(bytes);
}

function generateTOTP(secretKey, timeStep = 30) {
    if (!secretKey) return null;
    try {
        if (String(secretKey).startsWith('otpauth://')) secretKey = new URL(secretKey).searchParams.get('secret') || '';
        if (!/^[A-Z2-7\s=-]+$/i.test(secretKey)) return null;
        const key = base32Decode(secretKey);
        if (!key || key.length === 0) return null;
        const epoch = Math.floor(Date.now() / 1000);
        const counter = Math.floor(epoch / timeStep);
        const buf = Buffer.alloc(8);
        buf.writeBigInt64BE(BigInt(counter));
        const hmac = crypto.createHmac('sha1', key).update(buf).digest();
        const offset = hmac[hmac.length - 1] & 0xf;
        const code = ((hmac[offset] & 0x7f) << 24 |
            (hmac[offset + 1] & 0xff) << 16 |
            (hmac[offset + 2] & 0xff) << 8 |
            (hmac[offset + 3] & 0xff)) % 1000000;
        return code.toString().padStart(6, '0');
    } catch (e) {
        return null;
    }
}

// Tìm đường dẫn Google Chrome thật trên máy tính
function findBrowserExecutable() {
    const customPath = process.env.CHROME_BIN || process.env.GOOGLE_CHROME_BIN;
    if (customPath && fs.existsSync(customPath)) return customPath;

    const candidates = [
        'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
        'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
        path.join(process.env.LOCALAPPDATA || '', 'Google', 'Chrome', 'Application', 'chrome.exe'),
        'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
        'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
        ...require('./appPaths').unixBrowsers()
    ];

    for (const c of candidates) {
        if (c && fs.existsSync(c)) return c;
    }
    return null;
}

// Tìm cổng TCP trống cho remote debugging
function getAvailablePort(startPort = 9333) {
    return new Promise((resolve) => {
        const server = net.createServer();
        server.listen(startPort, '127.0.0.1', () => {
            const port = server.address().port;
            server.close(() => resolve(port));
        });
        server.on('error', () => {
            resolve(getAvailablePort(startPort + 1));
        });
    });
}

function fetchJson(url, timeoutMs = 2500) {
    return new Promise((resolve, reject) => {
        const req = http.get(url, { timeout: timeoutMs }, (res) => {
            let data = '';
            res.on('data', chunk => data += chunk);
            res.on('end', () => {
                try {
                    resolve(JSON.parse(data));
                } catch (e) {
                    reject(e);
                }
            });
        });
        req.on('error', reject);
        req.on('timeout', () => {
            req.destroy();
            reject(new Error('HTTP request timed out'));
        });
    });
}

// Quản lý file accounts.json (Đồng bộ duy nhất qua utils.js)
function loadAccounts(forceReload = false) {
    const { getAccounts, clearAccountsCache } = require('./utils');
    if (forceReload) clearAccountsCache();
    return getAccounts();
}

function saveAccountsData(data, sync = false) {
    const { saveAccounts } = require('./utils');
    saveAccounts(data, sync);
}

function getSafeProfileDir(profileName) {
    const accounts = loadAccounts();
    if (!accounts[profileName]) throw new Error('Profile không tồn tại: ' + profileName);
    const pDir = require('./profileIdentity').profileDirectory(PROFILES_DIR, profileName);
    if (!fs.existsSync(pDir)) fs.mkdirSync(pDir, { recursive: true });
    return pDir;
}

/**
 * Tự động xóa sạch toàn bộ lịch sử duyệt web & cache rác của Chrome (tương đương Ctrl + H -> Xóa toàn bộ dữ liệu duyệt web)
 * TUYỆT ĐỐI AN TOÀN: Giữ nguyên file Cookies và Login Data để không làm mất phiên đăng nhập Google.
 */
function cleanBrowsingData(profileDir) {
    if (!profileDir || !fs.existsSync(profileDir)) return false;
    const defaultDir = path.join(profileDir, 'Default');
    if (!fs.existsSync(defaultDir)) return false;

    const itemsToRemove = [
        path.join(defaultDir, 'Cache'),
        path.join(defaultDir, 'Code Cache'),
        path.join(defaultDir, 'GPUCache'),
        path.join(defaultDir, 'DawnCache'),
        path.join(defaultDir, 'GrShaderCache'),
        path.join(defaultDir, 'ShaderCache'),
        path.join(defaultDir, 'History'),
        path.join(defaultDir, 'History-journal'),
        path.join(defaultDir, 'Visited Links'),
        path.join(defaultDir, 'Shortcuts'),
        path.join(defaultDir, 'Top Sites'),
        path.join(defaultDir, 'Network Action Predictor'),
        path.join(defaultDir, 'Service Worker', 'CacheStorage'),
        path.join(defaultDir, 'Service Worker', 'ScriptCache'),
        path.join(defaultDir, 'Site Characteristics Database'),
        path.join(profileDir, 'Crashpad')
    ];

    for (const item of itemsToRemove) {
        try {
            if (fs.existsSync(item)) {
                const stat = fs.statSync(item);
                if (stat.isDirectory()) {
                    fs.rmSync(item, { recursive: true, force: true });
                } else {
                    fs.unlinkSync(item);
                }
            }
        } catch (_) {}
    }
    return true;
}

// Trích xuất token SNlM0e và credit từ cookie Google Flow
async function verifyFlowCookie(cookieStr, proxyStr = '') {
    if (!cookieStr) return null;
    const cleanCookie = cookieStr.trim();
    const headers = {
        'Accept': '*/*',
        'Accept-Language': 'vi,en-US;q=0.9,en;q=0.8',
        'Cookie': cleanCookie,
        'Origin': 'https://flow.google.com',
        'Referer': 'https://flow.google.com/',
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
        'Sec-Ch-Ua': '"Google Chrome";v="131", "Chromium";v="131", "Not_A Brand";v="24"',
        'Sec-Ch-Ua-Mobile': '?0',
        'Sec-Ch-Ua-Platform': '"Windows"',
        'Sec-Fetch-Dest': 'empty',
        'Sec-Fetch-Mode': 'cors',
        'Sec-Fetch-Site': 'same-origin',
        'X-Same-Domain': '1'
    };

    let httpsAgent = undefined;
    if (proxyStr) {
        const proxyInfo = parseProxyString(proxyStr);
        if (proxyInfo && proxyInfo.url) {
            try {
                const { HttpsProxyAgent } = require('https-proxy-agent');
                httpsAgent = new HttpsProxyAgent(proxyInfo.url);
            } catch (_) {}
        }
    }

    try {
        const res = await axios.get('https://flow.google.com/?pli=1', {
            headers,
            httpsAgent,
            maxRedirects: 5,
            validateStatus: s => s >= 200 && s < 400,
            timeout: 12000
        });

        if ([301, 302, 303, 307].includes(res.status) && (res.headers.location || '').includes('accounts.google.com')) {
            console.log('[verifyFlowCookie] Bị redirect sang accounts.google.com -> Chưa đăng nhập');
            return null; // Bị chuyển hướng sang đăng nhập
        }

        const html = typeof res.data === 'string' ? res.data : JSON.stringify(res.data);
        const atMatch = html.match(/"SNlM0e":\s*"([^"]+)"/) || html.match(/"SNlM0e":"([^"]+)"/);
        const fsidMatch = html.match(/"FdrFJe":\s*"([^"]+)"/) || html.match(/"FdrFJe":"([^"]+)"/);
        const blMatch = html.match(/"cfb2h":\s*"([^"]+)"/) || html.match(/"cfb2h":"([^"]+)"/);
        const projMatch = html.match(/href="https:\/\/flow\.google\.com\/project\/([a-zA-Z0-9-]+)/);

        if (!atMatch || !atMatch[1]) {
            return null;
        }

        const atToken = atMatch[1];
        const fsid = fsidMatch ? fsidMatch[1] : '';
        const bl = blMatch ? blMatch[1] : 'boq_labs-ai-sandbox-frontend_20261002.00_p0';
        let projectId = projMatch ? projMatch[1] : null;

        // Lấy credit thực tế nếu có thể (thử RPC nzlxg chuẩn mới, sau đó fallback j7hhxd)
        let credits = 0;
        try {
            const reqId = Math.floor(Math.random() * 9000000) + 1000000;
            const rpcUrl = `https://flow.google.com/_/AiSandboxAngularFrontend/data/batchexecute?rpcids=nzlxg&source-path=%2F&bl=${encodeURIComponent(bl)}&f.sid=${encodeURIComponent(fsid)}&hl=vi&_reqid=${reqId}&rt=c`;
            const freqData = JSON.stringify([[["nzlxg", "[]", null, "generic"]]]);
            const postBody = `f.req=${encodeURIComponent(freqData)}&at=${encodeURIComponent(atToken)}&`;
            const creditRes = await axios.post(rpcUrl, postBody, { headers: { ...headers, 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' }, httpsAgent, timeout: 8000 });
            const bodyStr = String(typeof creditRes.data === 'object' ? JSON.stringify(creditRes.data) : creditRes.data);
            const rawJsonMatch = bodyStr.match(/\["wrb.fr","nzlxg","(\[.*?\])"/);
            if (rawJsonMatch && rawJsonMatch[1]) {
                const parsed = JSON.parse(rawJsonMatch[1].replace(/\\"/g, '"').replace(/\\\\/g, '\\'));
                if (Array.isArray(parsed) && parsed.length > 0) {
                    const num = parseInt(parsed[0], 10);
                    if (!isNaN(num)) credits = num;
                }
            }
        } catch (_) {}

        if (!credits) {
            try {
                const reqId = Math.floor(Math.random() * 9000000) + 1000000;
                const rpcUrl = `https://flow.google.com/_/AiSandboxAngularFrontend/data/batchexecute?rpcids=j7hhxd&bl=${encodeURIComponent(bl)}&f.sid=${encodeURIComponent(fsid)}&hl=vi&_reqid=${reqId}&rt=c`;
                const freqData = JSON.stringify([[["j7hhxd", JSON.stringify([null, 2, [3, 4]]), null, "generic"]]]);
                const postBody = `f.req=${encodeURIComponent(freqData)}&at=${encodeURIComponent(atToken)}&`;
                const creditRes = await axios.post(rpcUrl, postBody, { headers: { ...headers, 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' }, httpsAgent, timeout: 8000 });
                const bodyStr = String(typeof creditRes.data === 'object' ? JSON.stringify(creditRes.data) : creditRes.data);
                const m = bodyStr.match(/\[\s*(\d{1,7})\s*,\s*\[\s*null\s*,\s*\[\s*3\s*,\s*4\s*\]/);
                if (m && m[1]) credits = parseInt(m[1], 10);
            } catch (_) {}
        }

        return {
            valid: true,
            atToken,
            projectId,
            credits
        };
    } catch (e) {
        return null;
    }
}


let activeBrowserProcesses = {};

// Đảm bảo đường dẫn truyền vào switch CLI của Chrome chuẩn xác
function getCleanPath(rawPath) {
    if (!rawPath) return rawPath;
    return path.resolve(rawPath);
}
let currentSyncResolvers = {};

// Trạng thái trực tiếp của từng profile (số xác thực điện thoại, thông báo...) cho giao diện
const liveStatus = {};
function setLiveStatus(name, patch) {
    liveStatus[name] = { ...(liveStatus[name] || {}), ...patch, updatedAt: Date.now() };
}
function clearLiveStatus(name) { delete liveStatus[name]; }
function getLiveStatus() { return liveStatus; }

function handleExtensionSync(data) {
    const { cookie, token, credits, projectId, name, userPrefix } = data || {};
    const accs = loadAccounts();
    const targetName = name || Object.keys(currentSyncResolvers)[0] || Object.keys(accs).find(k => accs[k].status === 'syncing') || Object.keys(accs)[0];
    if (!targetName) return { success: false, error: 'Không xác định được profile để đồng bộ' };

    const existing = accs[targetName] || {};
    const validProjId = (projectId && projectId !== '4fa70453-5c2f-41da-937f-e1e5aae80c27') ? projectId : (existing.projectId && existing.projectId !== '4fa70453-5c2f-41da-937f-e1e5aae80c27' ? existing.projectId : '');
    accs[targetName] = {
        ...existing,
        token: token || existing.token || '',
        cookie: cookie || existing.cookie || '',
        type: existing.type || 'normal',
        credits: credits !== undefined ? credits : existing.credits || 0,
        projectId: existing.projects?.length && existing.projectId ? existing.projectId : validProjId,
        userPrefix: userPrefix !== undefined ? userPrefix : existing.userPrefix || '',
        expires: 'Google Flow (Hoạt động)',
        profileDir: existing.profileDir || getSafeProfileDir(targetName),
        status: 'ready',
        lastSync: Date.now()
    };
    saveAccountsData(accs);
    console.log(`🎉 [ProfileManager] Đã đồng bộ thành công Cookie & Token từ Extension cho profile "${targetName}"!`);

    if (currentSyncResolvers[targetName]) {
        try {
            currentSyncResolvers[targetName]({
                success: true,
                cookie: accs[targetName].cookie,
                token: accs[targetName].token,
                credits: accs[targetName].credits,
                account: accs[targetName]
            });
        } catch (_) {}
        delete currentSyncResolvers[targetName];
    }

    return { success: true, profile: targetName, account: accs[targetName] };
}

/**
 * Khởi động Chrome với User Data Dir riêng cho từng profile
 * Tự động đăng nhập Email, Mật khẩu, 2FA và lấy cookie Google Flow
 */
async function launchProfileBrowser({
    name,
    email = '',
    password = '',
    twoFactorSecret = '',
    proxy = '',
    isHeadless = false,
    timeoutSeconds = 240,
    onProgress = null,
    isFixMode = false
}) {
    if (!name) throw new Error('Thiếu tên Profile');

    // Nếu trình duyệt của profile này đang chạy thì đóng lại để mở mới sạch sẽ
    if (activeBrowserProcesses[name]) {
        try {
            activeBrowserProcesses[name].kill('SIGTERM');
        } catch (_) {}
        delete activeBrowserProcesses[name];
    }

    const browserExe = findBrowserExecutable();
    if (!browserExe) {
        throw new Error('Không tìm thấy Google Chrome hoặc Microsoft Edge trên máy tính. Vui lòng cài đặt Google Chrome!');
    }

    const profileDir = getSafeProfileDir(name);

    // Xóa file lock cũ nếu có (CHÚ Ý: Giữ lại SingletonCookie để không làm hỏng session cookie validation của Chromium)
    for (const lock of ['SingletonLock', 'SingletonSocket']) {
        try {
            const p = path.join(profileDir, lock);
            if (fs.existsSync(p)) fs.unlinkSync(p);
        } catch (_) {}
    }

    // Tự động dọn dẹp sạch cache và lịch sử duyệt web cũ (tương đương Ctrl + H) trước khi mở Chrome
    cleanBrowsingData(profileDir);

    // Làm sạch trạng thái exit của Chrome trong Preferences để không kích hoạt Crash Recovery Mode
    const prefsPath = path.join(profileDir, 'Default', 'Preferences');
    if (fs.existsSync(prefsPath)) {
        try {
            const prefs = JSON.parse(fs.readFileSync(prefsPath, 'utf8'));
            if (prefs.profile) {
                prefs.profile.exit_type = 'Normal';
                prefs.profile.exited_cleanly = true;
            }
            fs.writeFileSync(prefsPath, JSON.stringify(prefs));
        } catch (_) {}
    }

    const activePortFile = path.join(profileDir, 'DevToolsActivePort');
    if (fs.existsSync(activePortFile)) {
        try { fs.unlinkSync(activePortFile); } catch (_) {}
    }

    // Cấu hình Proxy (nếu có)
    const curAccsBefore = loadAccounts();
    const existingAccBefore = curAccsBefore[name] || {};
    const effectiveProxy = (proxy !== undefined && proxy !== '') ? proxy.trim() : (existingAccBefore.proxy || '');
    const proxyInfo = parseProxyString(effectiveProxy);

    // Dùng dải port ngẫu nhiên 18000-28000 tránh Windows socket TIME_WAIT
    let port = 18000 + Math.floor(Math.random() * 10000);
    const cleanProfileDir = getCleanPath(profileDir);

    const args = [
        `--user-data-dir=${cleanProfileDir}`,
        '--profile-directory=Default',
        `--remote-debugging-port=${port}`,
        '--disable-blink-features=AutomationControlled',
        '--no-first-run',
        '--no-default-browser-check',
        '--disable-search-engine-choice-screen',
        '--disable-features=Translate,OptimizationGuideModelDownloading,OptimizationHintsUI,PrivacySandboxSettings4',
        '--disable-session-crashed-bubble',
        '--hide-crash-restore-bubble',
        '--password-store=basic',
        '--lang=vi-VN,vi,en-US,en',
        '--window-size=1200,850'
    ];

    if (proxyInfo && proxyInfo.chromeFlag) {
        args.push(`--proxy-server=${proxyInfo.chromeFlag}`);
        console.log(`🌐 [ProfileManager:${name}] Áp dụng Proxy cho Chrome: ${proxyInfo.chromeFlag}`);
    }

    if (isHeadless && !isFixMode) {
        args.push('--headless=new');
    }

    // Profile mới cần vào Google Login trước; Flow landing không luôn tự chuyển tới login.
    const storedProfile = loadAccounts()[name] || {};
    const needsLogin = !isFixMode && Boolean(email) && !storedProfile.cookie;
    args.push(needsLogin
        ? 'https://accounts.google.com/ServiceLogin?continue=' + encodeURIComponent('https://flow.google.com/?pli=1')
        : 'https://flow.google.com/?pli=1');

    if (onProgress) onProgress(isFixMode ? 'Đang mở Google Flow để chuyển đổi sang tài khoản thứ 2...' : 'Đang mở trình duyệt Chrome (đồng bộ trực tiếp qua DevTools)...');
    console.log(`🌐 [ProfileManager] Mở Chrome cho profile "${name}" qua DevTools CDP (Port: ${port}, FixMode: ${isFixMode}, Ẩn: ${isHeadless}${proxyInfo ? `, Proxy: ${proxyInfo.chromeFlag}` : ''})...`);

    const child = spawn(browserExe, args, { stdio: 'ignore' });
    activeBrowserProcesses[name] = child;
    activeBrowserPorts.set(name, port);
    fs.writeFileSync(path.join(profileDir, 'debug-port.json'), JSON.stringify({ port }));

    return new Promise((resolve) => {
        let resolved = false;
        let pollTimer = null;
        let timeoutTimer = null;
        let ws = null;
        let reqId = 1;

        currentSyncResolvers[name] = (result) => {
            if (!resolved) {
                resolved = true;
                gracefulClose().then(() => resolve(result));
            }
        };

        let hasAutoFilledEmail = false;
        let hasAutoFilledPassword = false;
        let hasAutoFilled2FA = false;
        let hasNavigatedToFlow = false;
        let hasSelectedFixAccount = false;
        let lastChooserNavTime = 0;
        let liveStatusState = { phoneNumber: '', message: '' };
        let capturedAtToken = null;
        let capturedProjectId = null;
        let capturedCredits = null;
        let capturedUserPrefix = isFixMode ? '/u/1' : '';
        let capturedFsid = null;
        let capturedBl = null;
        let tokenWaitStartTime = 0;

        let isCleaningUp = false;
        async function gracefulClose() {
            if (isCleaningUp) return;
            isCleaningUp = true;
            clearLiveStatus(name);
            delete currentSyncResolvers[name];
            if (pollTimer) clearInterval(pollTimer);
            if (timeoutTimer) clearTimeout(timeoutTimer);
            pollTimer = null;
            timeoutTimer = null;

            // 1. Gửi lệnh Browser.close qua CDP để Chrome tự lưu sạch sẽ toàn bộ Cookies/Session vào ổ đĩa và thoát
            try {
                if (ws && ws.readyState === WebSocket.OPEN) {
                    ws.send(JSON.stringify({ id: ++reqId, method: 'Browser.close' }));
                }
            } catch (_) {}

            // Chờ tối đa 5 giây xem Chrome có tự thoát sau Browser.close không để đảm bảo SQLite WAL commit
            const startWait = Date.now();
            while (Date.now() - startWait < 5000) {
                if (!child || child.killed || child.exitCode !== null) break;
                await new Promise(r => setTimeout(r, 200));
            }

            if (ws) {
                try { ws.close(); } catch (_) {}
                ws = null;
            }

            // 2. Chỉ cưỡng chế taskkill nếu sau 5 giây Chrome vẫn chưa thoát
            if (child && !child.killed && child.exitCode === null) {
                try { child.kill('SIGTERM'); } catch (_) {}
                try {
                    spawn('taskkill', ['/pid', String(child.pid), '/f', '/t'], { stdio: 'ignore' });
                } catch (_) {}
            }
            delete activeBrowserProcesses[name];
        }

        function cleanup() {
            gracefulClose().catch(() => {});
        }

        child.on('exit', () => {
            if (!resolved) {
                resolved = true;
                cleanup();
                resolve({ success: false, error: 'Trình duyệt đã bị đóng trước khi hoàn tất lấy Cookie.' });
            }
        });

        timeoutTimer = setTimeout(() => {
            if (!resolved) {
                resolved = true;
                cleanup();
                resolve({ success: false, error: 'Hết thời gian chờ đồng bộ Cookie (Timeout).' });
            }
        }, timeoutSeconds * 1000);

        let cdpConnected = false;
        let portDetected = false;
        let lastVerifyTime = 0;

        pollTimer = setInterval(async () => {
            if (resolved) return;

            // 0. Đồng bộ port nếu Chrome đã tạo DevToolsActivePort (chỉ đọc 1 lần khi port được sinh ra)
            if (!portDetected && fs.existsSync(activePortFile)) {
                try {
                    const lines = fs.readFileSync(activePortFile, 'utf8').trim().split(/\r?\n/);
                    if (lines[0]) {
                        const detected = parseInt(lines[0], 10);
                        if (detected > 0) {
                            if (detected !== port) {
                                port = detected;
                                console.log(`🌐 [ProfileManager:${name}] Đã phát hiện cổng DevTools thực tế: ${port}`);
                            }
                            portDetected = true;
                        }
                    }
                } catch (_) {}
            }

            try {
                // 1. Kết nối CDP Browser nếu chưa kết nối
                if (!cdpConnected || !ws || ws.readyState !== WebSocket.OPEN) {
                    try {
                        const versionInfo = await fetchJson(`http://127.0.0.1:${port}/json/version`, 1000);
                        if (versionInfo && versionInfo.webSocketDebuggerUrl) {
                            initCdpWebSocket(versionInfo.webSocketDebuggerUrl);
                        }
                    } catch (_) {
                        // Tiếp tục, không return để tab inspection phía dưới vẫn chạy bình thường
                    }
                }

                // 2. Yêu cầu lấy tất cả cookies từ trình duyệt qua Storage.getCookies (CDP chuẩn)
                if (ws && ws.readyState === WebSocket.OPEN) {
                    ws.send(JSON.stringify({
                        id: ++reqId,
                        method: 'Storage.getCookies'
                    }));
                }

                // 3. Kiểm tra các tab để tự động điền Email, Mật khẩu, 2FA hoặc xử lý trên Flow
                try {
                    const tabs = await fetchJson(`http://127.0.0.1:${port}/json`, 1200);
                    if (Array.isArray(tabs)) {
                        for (const tab of tabs) {
                            if (!tab.url || !tab.webSocketDebuggerUrl) continue;
                            if (tab.type && tab.type !== 'page') continue; // Bỏ qua background workers, iframes, devtools

                            const tabUrl = tab.url;

                            // 3.1. Chế độ Đồng bộ Fix: Kiểm tra trang Chọn tài khoản
                            if (isFixMode && (tabUrl.includes('accountchooser') || tabUrl.includes('AccountChooser') || tabUrl.includes('/v3/signin/accountchooser'))) {
                                inspectAccountChooserTab(tab.webSocketDebuggerUrl);
                                continue;
                            }

                            // 3.2. Chế độ Đồng bộ Fix: Nếu đang ở Flow và chưa chọn tài khoản thứ 2, để inspectFlowTab bấm Avatar và Chuyển đổi tài khoản
                            if (isFixMode && !hasSelectedFixAccount && tabUrl.includes('flow.google.com')) {
                                inspectFlowTab(tab.webSocketDebuggerUrl);
                                continue;
                            }

                            // 3.3. Xử lý trang Flow bình thường
                            if (tabUrl.includes('flow.google.com') || tabUrl.includes('labs.google')) {
                                inspectFlowTab(tab.webSocketDebuggerUrl);
                            } else if (tabUrl.includes('accounts.google.com')) {
                                inspectGoogleLoginTab(tab.webSocketDebuggerUrl);
                            } else if (tabUrl.includes('chrome://welcome')) {
                                navigateTab(tab.webSocketDebuggerUrl, 'https://flow.google.com/?pli=1');
                            }
                        }
                    }
                } catch (_) {}
            } catch (err) {
                console.warn(`[ProfileManager:${name}] Polling warning: ${err.message}`);
            }
        }, 900);

        function initCdpWebSocket(wsUrl) {
            try {
                if (ws) {
                    try { ws.close(); } catch (_) {}
                }
                ws = new WebSocket(wsUrl);
                ws.onopen = () => {
                    cdpConnected = true;
                    console.log(`🔌 [ProfileManager:${name}] Đã kết nối DevTools CDP Browser! Đang quét Cookie...`);
                    if (onProgress) onProgress('Đã kết nối Chrome DevTools, đang tự động quét Cookie...');
                    ws.send(JSON.stringify({ id: ++reqId, method: 'Storage.getCookies' }));

                    // Nếu proxy yêu cầu user/password, kích hoạt Fetch domain để giải mã xác thực HTTP 407 tự động
                    if (proxyInfo && proxyInfo.username) {
                        try {
                            ws.send(JSON.stringify({
                                id: ++reqId,
                                method: 'Fetch.enable',
                                params: { handleAuthRequests: true }
                            }));
                        } catch (_) {}
                    }
                };

                ws.onmessage = async (event) => {
                    try {
                        const msg = JSON.parse(event.data);
                        if (msg.error) {
                            console.warn(`⚠️ [ProfileManager:${name}] CDP Warning:`, msg.error);
                        }
                        // Xử lý xác thực Proxy tự động nếu có yêu cầu
                        if (msg.method === 'Fetch.authRequired' && proxyInfo && proxyInfo.username) {
                            const requestId = msg.params?.requestId;
                            if (requestId) {
                                ws.send(JSON.stringify({
                                    id: ++reqId,
                                    method: 'Fetch.continueWithAuth',
                                    params: {
                                        requestId,
                                        authChallengeResponse: {
                                            response: 'ProvideCredentials',
                                            username: proxyInfo.username,
                                            password: proxyInfo.password
                                        }
                                    }
                                }));
                                console.log(`🔑 [ProfileManager:${name}] Đã tự động điền xác thực Proxy qua CDP.`);
                            }
                        }
                        if (msg.result && Array.isArray(msg.result.cookies)) {
                            await handleCapturedCookies(msg.result.cookies);
                        }
                    } catch (_) {}
                };

                ws.onerror = (err) => {
                    cdpConnected = false;
                };
                ws.onclose = () => {
                    cdpConnected = false;
                };
            } catch (_) {
                cdpConnected = false;
            }
        }

        let lastCookieDebugTime = 0;
        async function handleCapturedCookies(allCookies) {
            if (resolved) return;

            // Lọc đúng các cookie của .google.com và flow.google.com (chuẩn Extension AutoViralX)
            const cookieMap = new Map();
            (allCookies || []).forEach(c => {
                if (c.domain === '.google.com' && c.name && c.value) {
                    cookieMap.set(c.name, c.value);
                }
            });
            (allCookies || []).forEach(c => {
                if ((c.domain === 'flow.google.com' || c.domain === '.flow.google.com') && c.name && c.value) {
                    cookieMap.set(c.name, c.value);
                }
            });

            const cookieParts = [];
            cookieMap.forEach((val, key) => {
                cookieParts.push(`${key}=${val}`);
            });
            const cookieStr = cookieParts.join('; ');

            const sidCookie = cookieMap.get('SID');
            const secure1Psid = cookieMap.get('__Secure-1PSID');
            const hasSapisid = cookieMap.has('SAPISID');
            const hasOsid = cookieMap.has('OSID') || cookieMap.has('__Secure-OSID');

            const now = Date.now();
            if (now - lastCookieDebugTime > 2500) {
                lastCookieDebugTime = now;
                console.log(`🍪 [ProfileManager:${name}] CDP: Nhận được ${allCookies.length} cookies từ trình duyệt.`);
                console.log(`🔍 [ProfileManager:${name}] Cookie Google/Flow (${cookieParts.length}): SID=${Boolean(sidCookie)}, 1PSID=${Boolean(secure1Psid)}, SAPISID=${hasSapisid}, OSID=${hasOsid}`);
            }

            // Kiểm tra đã đăng nhập tài khoản Google chưa
            const isGoogleLoggedIn = Boolean((sidCookie || secure1Psid) && hasSapisid);

            // BƯỚC 1: Nếu đã đăng nhập Google thành công và KHÔNG CÒN Ở TRANG ĐĂNG NHẬP / CHALLENGE
            if (isGoogleLoggedIn && !hasNavigatedToFlow) {
                if (isFixMode && !hasSelectedFixAccount) {
                    // Trong chế độ Đồng bộ Fix: Chưa chọn tài khoản thứ 2 thì giữ nguyên cho inspectAccountChooserTab xử lý
                    return;
                }
                try {
                    const tabs = await fetchJson(`http://127.0.0.1:${port}/json`, 1200);
                    if (Array.isArray(tabs) && tabs.length > 0) {
                        const pageTab = tabs.find(t => t.type === 'page' && t.url) || tabs[0];
                        const currentUrl = pageTab?.url || '';

                        const isInLoginChallenge = currentUrl.includes('/signin/') || currentUrl.includes('/challenge/') || currentUrl.includes('ServiceLogin');

                        if (!isInLoginChallenge) {
                            hasNavigatedToFlow = true;
                            liveStatusState = { phoneNumber: '', message: '' };
                            setLiveStatus(name, { phonePrompt: false, phoneNumber: '', message: '' });
                            if (onProgress) onProgress('✅ Đăng nhập Google thành công! Đang chuyển sang Google Flow...');

                            if (!isFixMode) {
                                console.log(`🚀 [ProfileManager:${name}] Đăng nhập Google thành công! Đang điều hướng sang https://flow.google.com/?pli=1...`);
                                if (pageTab && pageTab.webSocketDebuggerUrl) {
                                    navigateTab(pageTab.webSocketDebuggerUrl, 'https://flow.google.com/?pli=1');
                                }
                            } else {
                                console.log(`🚀 [ProfileManager:${name}] FixMode: Đã chọn tài khoản đúng trong Account Chooser, chờ Google tự chuyển hướng sang Flow...`);
                            }
                        }
                    }
                } catch (e) {
                    console.warn(`[ProfileManager:${name}] Lỗi kiểm tra điều hướng sang Flow:`, e.message);
                }
            }

            // BƯỚC 2: Khi đã có cookie Google, lấy token SNlM0e & Credits
            if (sidCookie || secure1Psid) {
                let atToken = capturedAtToken;
                let projectId = (capturedProjectId && capturedProjectId !== '4fa70453-5c2f-41da-937f-e1e5aae80c27') ? capturedProjectId : '';
                let credits = capturedCredits;

                // Nếu chưa có atToken, thử verify bằng cookieStr nếu đã có OSID hoặc đã chuyển sang Flow
                if (!atToken && (hasOsid || hasNavigatedToFlow)) {
                    const nowV = Date.now();
                    if (nowV - lastVerifyTime > 3500) {
                        lastVerifyTime = nowV;
                        const flowVerify = await verifyFlowCookie(cookieStr, effectiveProxy);
                        if (flowVerify && flowVerify.valid && flowVerify.atToken) {
                            atToken = flowVerify.atToken;
                            capturedAtToken = flowVerify.atToken;
                            if (flowVerify.projectId) {
                                projectId = flowVerify.projectId;
                                capturedProjectId = flowVerify.projectId;
                            }
                            if (flowVerify.credits !== undefined && flowVerify.credits !== null && !isNaN(flowVerify.credits)) {
                                credits = flowVerify.credits;
                                capturedCredits = flowVerify.credits;
                            }
                            console.log(`🎯 [ProfileManager:${name}] verifyFlowCookie thành công: Token=${atToken.substring(0, 15)}..., Credits=${credits}`);
                        }
                    }
                }

                if (atToken) {
                    // Nếu chưa có credit, đợi tối đa 5 giây để inspectFlowTab hoặc verifyFlowCookie lấy số dư
                    if (credits === null || credits === undefined || isNaN(credits)) {
                        if (!tokenWaitStartTime) tokenWaitStartTime = Date.now();
                        if (Date.now() - tokenWaitStartTime < 5000) {
                            if (onProgress) onProgress('🔑 Đã lấy Token SNlM0e, đang đợi truy vấn số dư Credit...');
                            console.log(`⏳ [ProfileManager:${name}] Đã có Token SNlM0e (${atToken.substring(0, 12)}...), đang đợi lấy số dư Credit...`);
                            return;
                        }
                        const curAccs = loadAccounts();
                        const prevCredits = curAccs[name]?.credits;
                        credits = (prevCredits !== undefined && prevCredits !== null && !isNaN(prevCredits)) ? prevCredits : 0;
                    }

                    resolved = true;
                    if (onProgress) onProgress(`🎉 Đã đồng bộ thành công! Token SNlM0e & Số dư: ${credits} credits. Đang lưu phiên...`);
                    console.log(`\n🎉 [ProfileManager] ĐỒNG BỘ THÀNH CÔNG PROFILE "${name}"!`);
                    console.log(`   - Số cookie Google Flow: ${cookieParts.length}`);
                    console.log(`   - Token SNlM0e: ${atToken}`);
                    console.log(`   - Số dư Credits: ${credits}`);
                    console.log(`   - Project ID: ${projectId}`);
                    if (effectiveProxy) console.log(`   - Proxy: ${effectiveProxy}`);

                    // Lưu vào accounts.json
                    const accs = loadAccounts();
                    const existing = accs[name] || {};
                    const finalProjId = (projectId && projectId !== '4fa70453-5c2f-41da-937f-e1e5aae80c27') ? projectId : (existing.projectId && existing.projectId !== '4fa70453-5c2f-41da-937f-e1e5aae80c27' ? existing.projectId : '');
                    accs[name] = {
                        ...existing,
                        token: atToken,
                        cookie: cookieStr,
                        type: existing.type || 'normal',
                        credits: credits,
                        projectId: existing.projects?.length && existing.projectId ? existing.projectId : finalProjId,
                        userPrefix: capturedUserPrefix || existing.userPrefix || '',
                        fsid: capturedFsid || existing.fsid || '',
                        bl: capturedBl || existing.bl || '',
                        expires: 'Google Flow (Hoạt động)',
                        email: email || existing.email || '',
                        password: password || existing.password || '',
                        twoFactorSecret: twoFactorSecret || existing.twoFactorSecret || '',
                        proxy: effectiveProxy || existing.proxy || '',
                        profileDir: profileDir,
                        status: 'ready',
                        lastSync: Date.now()
                    };
                    saveAccountsData(accs);
                    console.log(`💾 [ProfileManager] Đã lưu tài khoản "${name}" vào accounts.json.`);

                    // Đóng Chrome nhẹ nhàng bằng gracefulClose sau 3.5 giây để đảm bảo file Cookies SQLite được lưu hoàn toàn xuống ổ đĩa
                    setTimeout(async () => {
                        await gracefulClose();
                        resolve({
                            success: true,
                            cookie: cookieStr,
                            token: atToken,
                            credits: credits,
                            account: accs[name]
                        });
                    }, 3500);
                }
            }
        }


        function navigateTab(tabWsUrl, targetUrl) {
            try {
                const navWs = new WebSocket(tabWsUrl);
                navWs.onopen = () => {
                    navWs.send(JSON.stringify({
                        id: ++reqId,
                        method: 'Page.navigate',
                        params: { url: targetUrl }
                    }));
                    setTimeout(() => { try { navWs.close(); } catch (_) {} }, 1000);
                };
                navWs.onerror = () => { try { navWs.close(); } catch (_) {} };
            } catch (_) {}
        }

        // Tự động tương tác với tab Account Chooser (Chọn tài khoản trong chế độ Fix)
        let inspectingChooser = false;
        let lastChooserActionTime = 0;

        function inspectAccountChooserTab(tabWsUrl) {
            if (inspectingChooser) return;
            const now = Date.now();
            if (now - lastChooserActionTime < 1200) return;
            lastChooserActionTime = now;
            inspectingChooser = true;

            try {
                const tabWs = new WebSocket(tabWsUrl);
                let wsClosed = false;
                const safeClose = () => {
                    if (wsClosed) return;
                    wsClosed = true;
                    clearTimeout(timeout);
                    try { tabWs.close(); } catch (_) {}
                    inspectingChooser = false;
                };
                const timeout = setTimeout(safeClose, 6000);

                tabWs.onopen = () => {
                    const cleanEmail = (email || '').trim().toLowerCase();
                    const userPart = cleanEmail.includes('@') ? cleanEmail.split('@')[0] : cleanEmail;
                    const cleanName = (name || '').trim().toLowerCase();

                    const chooserScript = `
                        (() => {
                            const cleanEmail = ${JSON.stringify(cleanEmail)};
                            const userPart = ${JSON.stringify(userPart)};
                            const cleanName = ${JSON.stringify(cleanName)};

                            const isVisible = (el) => {
                                if (!el) return false;
                                const r = el.getBoundingClientRect();
                                const s = window.getComputedStyle(el);
                                return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none' && s.opacity !== '0';
                            };

                            // Tìm tất cả các phần tử đại diện cho tài khoản
                            const selectors = [
                                'div[data-identifier]', 'li[data-identifier]', '[data-email]',
                                'div[role="link"]', 'div[role="button"]', 'li', 'div[jscontroller]'
                            ];
                            const allItems = Array.from(document.querySelectorAll(selectors.join(','))).filter(isVisible);

                            let match = null;

                            // 1. Khớp chính xác data-identifier hoặc data-email
                            if (cleanEmail) {
                                match = allItems.find(el => {
                                    const id = (el.getAttribute('data-identifier') || el.getAttribute('data-email') || '').toLowerCase();
                                    return id === cleanEmail || id.includes(cleanEmail);
                                });
                            }

                            // 2. Khớp theo chuỗi text chứa email (ví dụ "ten.tai.khoan@gmail.com")
                            if (!match && cleanEmail) {
                                const textMatches = allItems.filter(el => {
                                    const txt = (el.innerText || el.textContent || '').toLowerCase();
                                    return txt.includes(cleanEmail) && !txt.includes('sử dụng một tài khoản khác') && !txt.includes('use another account');
                                });
                                if (textMatches.length > 0) {
                                    match = textMatches.find(el => el.getAttribute('role') === 'link' || el.getAttribute('role') === 'button') || textMatches[0];
                                }
                            }

                            // 3. Khớp theo username phần đầu email (ví dụ "dds910104")
                            if (!match && userPart && userPart.length >= 3) {
                                const userMatches = allItems.filter(el => {
                                    const txt = (el.innerText || el.textContent || '').toLowerCase();
                                    return txt.includes(userPart) && !txt.includes('sử dụng một tài khoản khác') && !txt.includes('use another account');
                                });
                                if (userMatches.length > 0) {
                                    match = userMatches.find(el => el.getAttribute('role') === 'link' || el.getAttribute('role') === 'button') || userMatches[0];
                                }
                            }

                            // 4. Khớp theo tên profile nếu không phải là số
                            if (!match && cleanName && isNaN(Number(cleanName)) && cleanName.length >= 3) {
                                const nameMatches = allItems.filter(el => {
                                    const txt = (el.innerText || el.textContent || '').toLowerCase();
                                    return txt.includes(cleanName) && !txt.includes('sử dụng một tài khoản khác');
                                });
                                if (nameMatches.length > 0) match = nameMatches[0];
                            }

                            // 5. Nếu chưa khớp tên/email, lọc danh sách các tài khoản đang có:
                            // User đã login tài khoản phụ thứ 2 để fix lỗi -> chọn tài khoản thứ 2 trong danh sách!
                            if (!match) {
                                const accountCandidates = allItems.filter(el => {
                                    const txt = (el.innerText || el.textContent || '').toLowerCase();
                                    const isOther = txt.includes('sử dụng một tài khoản khác') || txt.includes('use another account') || txt.includes('xóa tài khoản');
                                    const hasEmailFormat = txt.includes('@') && (txt.includes('.com') || txt.includes('.vn') || txt.includes('.net') || txt.includes('.org'));
                                    const hasId = el.getAttribute('data-identifier') || el.getAttribute('data-email');
                                    return (hasEmailFormat || hasId) && !isOther;
                                });

                                const uniqueAccounts = accountCandidates.filter(el => {
                                    return !accountCandidates.some(parent => parent !== el && parent.contains(el));
                                });

                                if (uniqueAccounts.length >= 2) {
                                    // Chọn tài khoản thứ 2 trong danh sách (tài khoản phụ được user thêm vào sau để fix lỗi)
                                    match = uniqueAccounts[1];
                                } else if (uniqueAccounts.length === 1) {
                                    match = uniqueAccounts[0];
                                }
                            }

                            if (match) {
                                const clickTarget = match.closest('div[role="link"], div[role="button"], li, a, [data-identifier]') || match;
                                try {
                                    clickTarget.scrollIntoView({ block: 'center' });
                                    clickTarget.focus();
                                    clickTarget.click();
                                    clickTarget.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true, view: window }));
                                    clickTarget.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true, view: window }));
                                    clickTarget.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, view: window }));
                                } catch (_) {
                                    clickTarget.click();
                                }
                                return { found: true, text: (clickTarget.innerText || clickTarget.getAttribute('data-identifier') || '').substring(0, 80) };
                            }

                            return { found: false };
                        })()
                    `;

                    tabWs.send(JSON.stringify({
                        id: 10,
                        method: 'Runtime.evaluate',
                        params: { expression: chooserScript, returnByValue: true }
                    }));
                };

                tabWs.onmessage = (ev) => {
                    try {
                        const data = JSON.parse(ev.data);
                        if (data.id === 10) {
                            clearTimeout(timeout);
                            const res = data.result?.result?.value;
                            if (res && res.found) {
                                hasSelectedFixAccount = true;
                                console.log(`🎯 [FixMode:${name}] Đã tìm thấy và CLICK chọn đúng tài khoản trong Account Chooser: "${res.text.replace(/\n/g, ' ')}"`);
                                if (onProgress) onProgress(`✅ Đã chọn đúng tài khoản: ${res.text.replace(/\n/g, ' ')}. Đang chuyển sang Google Flow...`);
                            }
                            safeClose();
                        }
                    } catch (_) {
                        safeClose();
                    }
                };

                tabWs.onerror = safeClose;
                tabWs.onclose = safeClose;
            } catch (_) {
                inspectingChooser = false;
            }
        }

        // Tự động tương tác với tab Google Login bằng CDP Native Input (Đảm bảo isTrusted: true để Google chấp nhận)
        let inspectingLogin = false;
        let lastActionTime = 0;
        let lastActionType = '';
        let hasSubmittedEmail = false;
        let lastEmailSubmitTime = 0;
        let hasSubmittedPassword = false;
        let lastPasswordSubmitTime = 0;
        let hasSubmitted2FA = false;
        let last2FASubmitTime = 0;

        function inspectGoogleLoginTab(tabWsUrl) {
            if (inspectingLogin) return;
            const now = Date.now();
            if (now - lastActionTime < 1500) return;

            inspectingLogin = true;

            try {
                const tabWs = new WebSocket(tabWsUrl);
                let wsClosed = false;
                const safeClose = () => {
                    if (wsClosed) return;
                    wsClosed = true;
                    try { tabWs.close(); } catch (_) {}
                    inspectingLogin = false;
                    clearTimeout(wsTimeout);
                };

                const wsTimeout = setTimeout(safeClose, 8000);

                tabWs.onopen = () => {
                    // Bước 1: Yêu cầu cookies từ chính tab này luôn để tăng tốc độ bắt cookie
                    tabWs.send(JSON.stringify({
                        id: 1,
                        method: 'Network.getCookies'
                    }));

                    // Bước 2: Phân tích trạng thái DOM hiện tại của trang Google Login
                    const currentTotp = generateTOTP(twoFactorSecret);
                    const targetEmail = email || '';
                    const targetPwd = password || '';

                    const inspectScript = `
                        (() => {
                            const isVisible = (el) => {
                                if (!el) return false;
                                const r = el.getBoundingClientRect();
                                const s = window.getComputedStyle(el);
                                return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none' && s.opacity !== '0';
                            };

                            // 0. KIỂM TRA GOOGLE CÓ ĐANG BUSY/LOADING KHÔNG (THANH XANH TIẾN TRÌNH HOẶC NÚT ĐANG CHỜ)
                            const progressBars = [...document.querySelectorAll('div[role="progressbar"], .A9uVGf, [aria-busy="true"]')];
                            const visibleInput = [...document.querySelectorAll('input')].some(el => isVisible(el) && !el.disabled && ['email', 'password', 'text', 'tel', 'number'].includes(el.type));
                            if (progressBars.some(isVisible) && !visibleInput) {
                                return { step: 'busy_loading' };
                            }

                            // Kiểm tra thông báo lỗi của Google
                            const errEl = document.querySelector('[aria-live="assertive"], [jsname="B1Abe"]');
                            const errText = (errEl && isVisible(errEl)) ? (errEl.innerText || '').trim() : '';

                            const targetEmail = ${JSON.stringify(targetEmail)};
                            const targetPwd = ${JSON.stringify(targetPwd)};
                            const targetTotp = ${JSON.stringify(currentTotp)};
                            const href = location.href;
                            const bodyText = (document.body.innerText || '').toLowerCase();

                            // 1. ƯU TIÊN HÀNG ĐẦU: Ô NHẬP MẬT KHẨU (PASSWORD)
                            const pwdInputs = [...document.querySelectorAll('input[name="Passwd"], input[type="password"], input[name="password"]')];
                            const pwdInput = pwdInputs.find(isVisible);
                            if (pwdInput && targetPwd) {
                                pwdInput.focus();
                                return {
                                    step: 'input_password',
                                    currentVal: pwdInput.value || '',
                                    hasError: Boolean(errText),
                                    errorMsg: errText
                                };
                            }

                            // 2. MÃ 2FA TOTP (GOOGLE AUTHENTICATOR)
                            const totpInputs = [...document.querySelectorAll('#totpPin, input[name="totpPin"], input[id="idvPin"], input[autocomplete="one-time-code"]')];
                            const totpInput = totpInputs.find(isVisible);
                            if (totpInput && targetTotp) {
                                totpInput.focus();
                                return {
                                    step: 'input_2fa',
                                    currentVal: totpInput.value || '',
                                    hasError: Boolean(errText),
                                    errorMsg: errText
                                };
                            }

                            // 3. XÁC THỰC TRÊN ĐIỆN THOẠI (GOOGLE PHONE PROMPT)
                            const isPhonePrompt = /challenge\\/(dp|ipp|iap)/.test(href) ||
                                bodyText.includes('check your phone') || bodyText.includes('kiểm tra điện thoại') ||
                                bodyText.includes('tap yes') || bodyText.includes('chạm vào') ||
                                bodyText.includes('google sent a notification') || bodyText.includes('google đã gửi thông báo');
                            
                            if (isPhonePrompt && (!totpInput || !isVisible(totpInput))) {
                                let best = null, bestSize = 0;
                                for (const el of document.querySelectorAll('div, span, strong, h1, h2')) {
                                    if (el.children.length > 0) continue;
                                    const t = (el.innerText || '').trim();
                                    if (!/^\\d{1,3}$/.test(t) || !isVisible(el)) continue;
                                    const fs = parseFloat(getComputedStyle(el).fontSize) || 0;
                                    if (fs > bestSize) { bestSize = fs; best = t; }
                                }
                                return { step: 'phone_prompt', number: best || '' };
                            }

                            // 4. NẾU ĐANG Ở MÀN HÌNH CHỌN CÁCH XÁC MINH 2FA: Bấm 'Ứng dụng xác thực' / 'Authenticator'
                            if (targetTotp && (!totpInput || !isVisible(totpInput)) && (href.includes('challenge') || bodyText.includes('xác minh') || bodyText.includes('verify'))) {
                                const challengeItems = [...document.querySelectorAll('div[data-challengeindex], li, div[role="link"], div[role="button"]')];
                                for (const it of challengeItems) {
                                    if (!isVisible(it)) continue;
                                    const text = (it.innerText || '').toLowerCase();
                                    if (text.includes('authenticator') || text.includes('ứng dụng xác thực') || text.includes('mã từ ứng dụng')) {
                                        it.click();
                                        return { step: 'clicked_totp_option' };
                                    }
                                }
                            }

                            // 5. MÀN HÌNH BẢO MẬT / PASSKEY: Bấm Bỏ qua / Không phải bây giờ
                            const allActionEls = [...document.querySelectorAll('button, a, div[role="button"]')];
                            for (const b of allActionEls) {
                                if (!isVisible(b)) continue;
                                const t = (b.innerText || '').trim().toLowerCase();
                                if (['không phải bây giờ', 'not now', 'bỏ qua', 'skip', 'để sau'].includes(t)) {
                                    b.click();
                                    return { step: 'clicked_skip' };
                                }
                            }

                            // 6. MÀN HÌNH TIẾP TỤC / TÔI HIỂU / CHO PHÉP
                            for (const b of allActionEls) {
                                if (!isVisible(b)) continue;
                                const t = (b.innerText || '').trim().toLowerCase();
                                if (['tiếp tục', 'continue', 'cho phép', 'allow', 'tôi hiểu', 'i understand', 'xác nhận'].includes(t)) {
                                    b.click();
                                    return { step: 'clicked_continue' };
                                }
                            }

                            // 7. MÀN HÌNH CHỌN TÀI KHOẢN (CHỈ CHẠY KHI Ở MÀN HÌNH ACCOUNT CHOOSER VÀ KHÔNG Ở MÀN HÌNH PASSWORD)
                            if (href.includes('AccountChooser') || (!pwdInput && !totpInput && href.includes('identifier') && document.querySelectorAll('ul li[data-identifier]').length > 0)) {
                                const accountListItems = [...document.querySelectorAll('ul li[data-identifier], div[role="list"] div[data-identifier]')];
                                if (accountListItems.length > 0 && targetEmail) {
                                    const matchedItem = accountListItems.find(it => {
                                        const id = it.getAttribute('data-identifier') || '';
                                        const txt = (it.innerText || '').toLowerCase();
                                        return id.toLowerCase() === targetEmail.toLowerCase() || txt.includes(targetEmail.toLowerCase());
                                    });
                                    if (matchedItem && isVisible(matchedItem)) {
                                        matchedItem.click();
                                        return { step: 'clicked_account' };
                                    }
                                    const useAnotherBtn = allActionEls.find(el => {
                                        const t = (el.innerText || '').trim().toLowerCase();
                                        return (t.includes('sử dụng một tài khoản khác') || t.includes('sử dụng tài khoản khác') || t.includes('use another account')) && isVisible(el);
                                    });
                                    if (useAnotherBtn) {
                                        useAnotherBtn.click();
                                        return { step: 'clicked_use_another' };
                                    }
                                }
                            }

                            // 8. Ô NHẬP EMAIL (CHỈ KHI KHÔNG CÓ Ô PASSWORD VÀ KHÔNG CÓ Ô 2FA)
                            if (!pwdInput && !totpInput) {
                                const emailInputs = [...document.querySelectorAll('#identifierId, input[name="identifier"], input[type="email"]')];
                                const emailInput = emailInputs.find(isVisible);
                                if (emailInput && targetEmail) {
                                    emailInput.focus();
                                    return {
                                        step: 'input_email',
                                        currentVal: emailInput.value || '',
                                        hasError: Boolean(errText),
                                        errorMsg: errText
                                    };
                                }
                            }

                            return { step: 'none' };
                        })()
                    `;

                    tabWs.send(JSON.stringify({
                        id: 2,
                        method: 'Runtime.evaluate',
                        params: { expression: inspectScript, returnByValue: true }
                    }));
                };

                tabWs.onmessage = async (ev) => {
                    try {
                        const data = JSON.parse(ev.data);
                        if (data.error || data.result?.exceptionDetails) {
                            const message = data.error?.message || data.result?.exceptionDetails?.text || 'CDP tự điền gặp lỗi';
                            console.warn(`[ProfileManager:${name}] Auto-login: ${message}`);
                            setLiveStatus(name, { message: 'Không tự điền được: ' + message });
                            safeClose();
                            return;
                        }

                        // Nhận cookies từ tab
                        if (data.id === 1 && data.result && Array.isArray(data.result.cookies)) {
                            await handleCapturedCookies(data.result.cookies);
                        }

                        // Nhận kết quả phân tích DOM
                        if (data.id === 2 && data.result?.result?.value) {
                            const res = data.result.result.value;
                            const currentTotp = generateTOTP(twoFactorSecret);
                            const targetEmail = email || '';
                            const targetPwd = password || '';

                            // Nếu Google đang bận loading, giữ nguyên không thao tác thêm
                            if (res.step === 'busy_loading') {
                                safeClose();
                                return;
                            }

                            if (res.step === 'input_email') {
                                // Nếu vừa mới submit email trong vòng 8 giây qua và không có lỗi, chờ Google chuyển trang
                                if (hasSubmittedEmail && !res.hasError && (Date.now() - lastEmailSubmitTime < 8000)) {
                                    safeClose();
                                    return;
                                }

                                hasSubmittedEmail = true;
                                lastEmailSubmitTime = Date.now();
                                lastActionTime = Date.now() + 2000;
                                lastActionType = 'email';
                                console.log(`🔑 [ProfileManager:${name}] Đang nhập Email bằng CDP Native Input: ${targetEmail}`);
                                setLiveStatus(name, { message: `Đang điền Email: ${targetEmail}...` });
                                if (onProgress) onProgress(`Đang điền Email: ${targetEmail}...`);

                                // Xóa giá trị cũ trong ô email để tránh bị nối đuôi chuỗi
                                tabWs.send(JSON.stringify({
                                    id: 19,
                                    method: 'Runtime.evaluate',
                                    params: { expression: `(() => { const e = [...document.querySelectorAll('#identifierId, input[name="identifier"], input[type="email"]')].find(x => x.getBoundingClientRect().width > 0 && !x.disabled); if (e) { e.focus(); e.select(); e.value = ''; } })()` }
                                }));

                                // Gửi text bằng CDP Native Input
                                tabWs.send(JSON.stringify({
                                    id: 20,
                                    method: 'Input.insertText',
                                    params: { text: targetEmail }
                                }));

                                setTimeout(() => {
                                    // Nhấn Enter & click button Next đúng 1 lần
                                    tabWs.send(JSON.stringify({
                                        id: 21,
                                        method: 'Input.dispatchKeyEvent',
                                        params: { type: 'rawKeyDown', windowsVirtualKeyCode: 13, key: 'Enter', code: 'Enter', text: '\r' }
                                    }));
                                    tabWs.send(JSON.stringify({
                                        id: 22,
                                        method: 'Input.dispatchKeyEvent',
                                        params: { type: 'keyUp', windowsVirtualKeyCode: 13, key: 'Enter', code: 'Enter', text: '\r' }
                                    }));
                                    tabWs.send(JSON.stringify({
                                        id: 23,
                                        method: 'Runtime.evaluate',
                                        params: { expression: `document.querySelector('#identifierNext button, #identifierNext')?.click()` }
                                    }));
                                    safeClose();
                                }, 350);
                                return;
                            } else if (res.step === 'input_password') {
                                // Nếu vừa mới submit password trong vòng 10 giây qua và không có lỗi, chờ Google xác thực
                                if (hasSubmittedPassword && !res.hasError && (Date.now() - lastPasswordSubmitTime < 10000)) {
                                    safeClose();
                                    return;
                                }

                                hasSubmittedPassword = true;
                                lastPasswordSubmitTime = Date.now();
                                lastActionTime = Date.now() + 2500;
                                lastActionType = 'password';
                                console.log(`🔑 [ProfileManager:${name}] Đang nhập Mật khẩu bằng CDP Native Input...`);
                                setLiveStatus(name, { message: 'Đang điền Mật khẩu...' });
                                if (onProgress) onProgress('Đang điền Mật khẩu...');

                                // Xóa giá trị cũ trong ô mật khẩu để tránh bị nối đuôi chuỗi
                                tabWs.send(JSON.stringify({
                                    id: 29,
                                    method: 'Runtime.evaluate',
                                    params: { expression: `(() => { const p = [...document.querySelectorAll('input[name="Passwd"], input[type="password"], input[name="password"]')].find(x => x.getBoundingClientRect().width > 0 && !x.disabled); if (p) { p.focus(); p.select(); p.value = ''; } })()` }
                                }));

                                tabWs.send(JSON.stringify({
                                    id: 30,
                                    method: 'Input.insertText',
                                    params: { text: targetPwd }
                                }));

                                setTimeout(() => {
                                    tabWs.send(JSON.stringify({
                                        id: 31,
                                        method: 'Input.dispatchKeyEvent',
                                        params: { type: 'rawKeyDown', windowsVirtualKeyCode: 13, key: 'Enter', code: 'Enter', text: '\r' }
                                    }));
                                    tabWs.send(JSON.stringify({
                                        id: 32,
                                        method: 'Input.dispatchKeyEvent',
                                        params: { type: 'keyUp', windowsVirtualKeyCode: 13, key: 'Enter', code: 'Enter', text: '\r' }
                                    }));
                                    tabWs.send(JSON.stringify({
                                        id: 33,
                                        method: 'Runtime.evaluate',
                                        params: { expression: `document.querySelector('#passwordNext button, #passwordNext')?.click()` }
                                    }));
                                    safeClose();
                                }, 350);
                                return;
                            } else if (res.step === 'input_2fa' && currentTotp) {
                                if (hasSubmitted2FA && !res.hasError && (Date.now() - last2FASubmitTime < 10000)) {
                                    safeClose();
                                    return;
                                }

                                hasSubmitted2FA = true;
                                last2FASubmitTime = Date.now();
                                lastActionTime = Date.now() + 2500;
                                lastActionType = '2fa';
                                console.log(`🔑 [ProfileManager:${name}] Đang nhập mã 2FA TOTP`);
                                setLiveStatus(name, { message: 'Đang điền mã 2FA TOTP...' });
                                if (onProgress) onProgress('Đang điền mã 2FA TOTP...');

                                tabWs.send(JSON.stringify({
                                    id: 39,
                                    method: 'Runtime.evaluate',
                                    params: { expression: `(() => { const t = [...document.querySelectorAll('#totpPin, input[name="totpPin"], input[id="idvPin"], input[autocomplete="one-time-code"]')].find(x => x.getBoundingClientRect().width > 0 && !x.disabled); if (t) { t.focus(); t.select(); t.value = ''; } })()` }
                                }));

                                tabWs.send(JSON.stringify({
                                    id: 40,
                                    method: 'Input.insertText',
                                    params: { text: currentTotp }
                                }));

                                setTimeout(() => {
                                    tabWs.send(JSON.stringify({
                                        id: 41,
                                        method: 'Input.dispatchKeyEvent',
                                        params: { type: 'rawKeyDown', windowsVirtualKeyCode: 13, key: 'Enter', code: 'Enter', text: '\r' }
                                    }));
                                    tabWs.send(JSON.stringify({
                                        id: 42,
                                        method: 'Input.dispatchKeyEvent',
                                        params: { type: 'keyUp', windowsVirtualKeyCode: 13, key: 'Enter', code: 'Enter', text: '\r' }
                                    }));
                                    tabWs.send(JSON.stringify({
                                        id: 43,
                                        method: 'Runtime.evaluate',
                                        params: { expression: `document.querySelector('#totpNext button, #totpNext')?.click()` }
                                    }));
                                    safeClose();
                                }, 350);
                                return;
                            } else if (res.step === 'phone_prompt') {
                                const num = res.number || '';
                                if (!liveStatusState.phoneNumber || liveStatusState.phoneNumber !== num) {
                                    console.log(`📱 [ProfileManager:${name}] Google yêu cầu xác thực điện thoại, số: ${num || '(không có số)'}`);
                                }
                                liveStatusState = {
                                    phoneNumber: num,
                                    message: num ? `Mở điện thoại, chọn số ${num} để xác thực đăng nhập Google` : 'Hãy xác nhận đăng nhập trên điện thoại của bạn'
                                };
                                setLiveStatus(name, { phonePrompt: true, phoneNumber: num, message: liveStatusState.message });
                            } else if (liveStatusState.phonePrompt) {
                                liveStatusState = { phoneNumber: '', message: '' };
                                setLiveStatus(name, { phonePrompt: false, phoneNumber: '', message: '' });
                            }

                            if (res.step === 'clicked_account') {
                                console.log(`🔑 [ProfileManager:${name}] Đã chọn tài khoản ${targetEmail} trong danh sách.`);
                            } else if (res.step === 'clicked_use_another') {
                                console.log(`🔑 [ProfileManager:${name}] Đã bấm "Sử dụng tài khoản khác".`);
                            } else if (res.step === 'clicked_totp_option') {
                                console.log(`🔑 [ProfileManager:${name}] Đã chọn phương thức Authenticator.`);
                            } else if (res.step === 'clicked_skip' || res.step === 'clicked_continue') {
                                console.log(`🔑 [ProfileManager:${name}] Đã bấm Bỏ qua / Tiếp tục.`);
                            }

                            safeClose();
                        }
                    } catch (_) {
                        safeClose();
                    }
                };

                tabWs.onerror = safeClose;
                tabWs.onclose = safeClose;
            } catch (_) {
                inspectingLogin = false;
            }
        }

        // Tự động tương tác với tab Flow: Đóng popup Avatar và trích xuất token SNlM0e trực tiếp
        let inspectingFlow = false;
        let lastFlowInspectTime = 0;
        function inspectFlowTab(tabWsUrl) {
            if (inspectingFlow) return;
            const now = Date.now();
            if (now - lastFlowInspectTime < 1500) return;
            lastFlowInspectTime = now;
            inspectingFlow = true;

            try {
                const tabWs = new WebSocket(tabWsUrl);
                const safeCloseTab = () => {
                    inspectingFlow = false;
                    try { tabWs.close(); } catch (_) {}
                };

                const tabTimeout = setTimeout(safeCloseTab, 6000);

                tabWs.onopen = () => {
                    // Gửi Escape key để đóng dialog/popup nếu có
                    if (!isFixMode || hasSelectedFixAccount) {
                        tabWs.send(JSON.stringify({
                            id: 1,
                            method: 'Input.dispatchKeyEvent',
                            params: { type: 'rawKeyDown', windowsVirtualKeyCode: 27, key: 'Escape', code: 'Escape' }
                        }));
                        tabWs.send(JSON.stringify({
                            id: 2,
                            method: 'Input.dispatchKeyEvent',
                            params: { type: 'keyUp', windowsVirtualKeyCode: 27, key: 'Escape', code: 'Escape' }
                        }));
                    }

                    const evalScript = `
                        (async () => {
                            // 0. CHẾ ĐỘ ĐỒNG BỘ FIX: Tự động bấm Avatar để mở menu và bấm "Chuyển đổi tài khoản"
                            if (${JSON.stringify(Boolean(isFixMode))} && !${JSON.stringify(Boolean(hasSelectedFixAccount))}) {
                                try {
                                    // A. Tìm nút "Chuyển đổi tài khoản" (Switch account) đã hiện trên màn hình chưa
                                    const allClickable = Array.from(document.querySelectorAll('a, button, div[role="button"], span[role="button"], div[role="link"], span'));
                                    const switchBtn = allClickable.find(el => {
                                        const t = (el.innerText || el.textContent || '').trim().toLowerCase();
                                        const href = (el.getAttribute('href') || '').toLowerCase();
                                        return (t === 'chuyển đổi tài khoản' || t === 'switch account' || t.includes('chuyển đổi tài khoản') || t.includes('switch account') || href.includes('accountchooser')) && el.children.length <= 1;
                                    });

                                    if (switchBtn) {
                                        const clickTarget = switchBtn.closest('a, button, [role="button"], [role="link"]') || switchBtn;
                                        clickTarget.scrollIntoView({ block: 'center' });
                                        clickTarget.click();
                                        return JSON.stringify({ action: 'clicked_switch_account' });
                                    }

                                    // B. Nếu chưa mở menu popup, tìm avatar Google ở góc trên bên phải trang Flow để click mở
                                    const avatarSelectors = [
                                        'header a[href*="SignOutOptions"]',
                                        'a[href*="SignOutOptions"]',
                                        'header [aria-label*="Google" i]',
                                        'a[aria-label*="Tài khoản Google" i]',
                                        'a[aria-label*="Google Account" i]',
                                        'button[aria-label*="Tài khoản Google" i]',
                                        'button[aria-label*="Google Account" i]',
                                        'header img[src*="googleusercontent.com"]',
                                        'img[src*="googleusercontent.com"]'
                                    ];
                                    for (const sel of avatarSelectors) {
                                        const av = document.querySelector(sel);
                                        if (av) {
                                            const clickTarget = av.closest('a, button, [role="button"]') || av;
                                            clickTarget.click();
                                            return JSON.stringify({ action: 'clicked_avatar' });
                                        }
                                    }

                                    // C. Fallback: Nếu không tìm thấy các nút sau 4 giây, tự điều hướng tới Account Chooser
                                    window.location.href = 'https://accounts.google.com/v3/signin/accountchooser?continue=https%3A%2F%2Fflow.google.com%2F%3Fpli%3D1';
                                    return JSON.stringify({ action: 'redirected_to_chooser' });
                                } catch (_) {}
                            }
                            // 1. Tự động đóng popup Create your avatar
                            try {
                                const allEls = Array.from(document.querySelectorAll('*'));
                                const avatarEl = allEls.find(el => {
                                    const t = (el.textContent || '').trim().toLowerCase();
                                    return (t === 'create your avatar' || t.includes('your face, your voice')) && el.children.length === 0;
                                });
                                if (avatarEl) {
                                    const modal = avatarEl.closest('[role="dialog"], dialog, [aria-modal="true"]') ||
                                                  avatarEl.parentElement?.parentElement?.parentElement ||
                                                  avatarEl.parentElement?.parentElement;
                                    if (modal) {
                                        const btns = Array.from(modal.querySelectorAll('button, div[role="button"], span[role="button"], svg, path, a'));
                                        for (const b of btns) {
                                            const t = (b.innerText || b.textContent || '').trim().toLowerCase();
                                            if (t !== 'get started' && !t.includes('get started')) {
                                                const clickTarget = b.closest('button, [role="button"]') || b;
                                                clickTarget.click();
                                                break;
                                            }
                                        }
                                    }
                                }

                                const closeBtns = document.querySelectorAll('button[aria-label*="close" i], button[aria-label*="đóng" i], button[aria-label*="dismiss" i], .close-button, [data-icon="close"]');
                                closeBtns.forEach(b => b.click());

                                const backdrop = document.querySelector('.cdk-overlay-backdrop, [class*="backdrop"], [class*="overlay"]');
                                if (backdrop) backdrop.click();
                            } catch (_) {}

                            // 2. Trích xuất SNlM0e trực tiếp từ context Flow
                            let at = null;
                            let proj = null;
                            let userPrefix = '';
                            let fsid = '';
                            let bl = '';
                            try {
                                const uMatch = window.location.pathname.match(/^(\/u\/\d+)/);
                                if (uMatch) userPrefix = uMatch[1];
                            } catch (_) {}

                            try {
                                if (window.WIZ_global_data) {
                                    at = window.WIZ_global_data.SNlM0e || window.WIZ_global_data.oB3pye || null;
                                    fsid = window.WIZ_global_data.FdrFJe || '';
                                    bl = window.WIZ_global_data.cfb2h || '';
                                }
                            } catch (_) {}

                            if (!at) {
                                const html = document.documentElement.innerHTML;
                                const m = html.match(/"SNlM0e":\\s*"([^"]+)"/) || html.match(/"SNlM0e":"([^"]+)"/);
                                if (m && m[1]) at = m[1];
                            }

                            if (!at) {
                                try {
                                    const fetchUrl = (userPrefix || '') + '/?pli=1';
                                    const resp = await window.fetch(fetchUrl, { credentials: 'include' });
                                    const text = await resp.text();
                                    const m = text.match(/"SNlM0e":\\s*"([^"]+)"/) || text.match(/"SNlM0e":"([^"]+)"/);
                                    if (m && m[1]) at = m[1];
                                    const pm = text.match(/href="https:\\/\\/flow\\.google\\.com\\/project\\/([a-zA-Z0-9-]+)/);
                                    if (pm && pm[1]) proj = pm[1];
                                } catch (_) {}
                            }

                            if (!proj) {
                                try {
                                    const projM = document.documentElement.innerHTML.match(/href="https:\/\/flow\.google\.com\/project\/([a-zA-Z0-9-]+)/) ||
                                                  window.location.pathname.match(/\/project\/([a-zA-Z0-9-]+)/);
                                    if (projM && projM[1]) proj = projM[1];
                                } catch (_) {}
                            }

                            // Nếu chưa có project ID nhưng đã có atToken, tự động tạo mới Project qua RPC jHPbke ngay trong tab!
                            if (!proj && at) {
                                try {
                                    const pReqId = Math.floor(Math.random() * 9000000) + 1000000;
                                    const bl = window.WIZ_global_data?.cfb2h || 'boq_labs-ai-sandbox-frontend_20261002.00_p0';
                                    const fsid = window.WIZ_global_data?.FdrFJe || '';
                                    const targetPath = (userPrefix || '') + (window.location.pathname.startsWith('/project/') ? window.location.pathname : '/');
                                    const pTitle = "Project " + new Date().toISOString().replace(/T/, ' ').slice(0, 16);
                                    const pInner = JSON.stringify(["projects/*", [null, [pTitle]], [null, 22]]);
                                    const pFreq = JSON.stringify([[["jHPbke", pInner, null, "generic"]]]);
                                    const pBody = "f.req=" + encodeURIComponent(pFreq) + "&at=" + encodeURIComponent(at) + "&";
                                    const pUrl = (userPrefix || '') + '/_/AiSandboxAngularFrontend/data/batchexecute?rpcids=jHPbke&source-path=' + encodeURIComponent(targetPath) + '&bl=' + encodeURIComponent(bl) + '&f.sid=' + encodeURIComponent(fsid) + '&hl=vi&_reqid=' + pReqId + '&rt=c';
                                    const pRes = await window.fetch(pUrl, {
                                        method: 'POST',
                                        headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=utf-8' },
                                        body: pBody,
                                        credentials: 'include'
                                    });
                                    const pText = await pRes.text();
                                    const pMatch = pText.match(/\\["wrb\\.fr","jHPbke","\\[\\\\"([a-f0-9-]+)\\\\"/);
                                    if (pMatch && pMatch[1]) proj = pMatch[1];
                                } catch (_) {}
                            }

                            // 3. Trích xuất Credits từ Google Flow bằng RPC nzlxg
                            let credits = null;
                            if (at) {
                                try {
                                    const reqId = Math.floor(Math.random() * 9000000) + 1000000;
                                    const bl = window.WIZ_global_data?.cfb2h || 'boq_labs-ai-sandbox-frontend_20261002.00_p0';
                                    const fsid = window.WIZ_global_data?.FdrFJe || '';
                                    const targetPath = (userPrefix || '') + (window.location.pathname.startsWith('/project/') ? window.location.pathname : '/');
                                    const rpcUrl = (userPrefix || '') + '/_/AiSandboxAngularFrontend/data/batchexecute?rpcids=nzlxg&source-path=' + encodeURIComponent(targetPath) + '&bl=' + encodeURIComponent(bl) + '&f.sid=' + encodeURIComponent(fsid) + '&hl=vi&_reqid=' + reqId + '&rt=c';
                                    const postData = 'f.req=' + encodeURIComponent(JSON.stringify([[["nzlxg", "[]", null, "generic"]]])) + '&at=' + encodeURIComponent(at) + '&';

                                    const creditRes = await window.fetch(rpcUrl, {
                                        method: 'POST',
                                        headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=utf-8' },
                                        body: postData,
                                        credentials: 'include'
                                    });
                                    const creditText = await creditRes.text();
                                    const rawJsonMatch = creditText.match(/\\["wrb.fr","nzlxg","(\\[.*?\\])"/);
                                    if (rawJsonMatch && rawJsonMatch[1]) {
                                        const clean = rawJsonMatch[1].replace(/\\\\"/g, '"').replace(/\\\\\\\\/g, '\\\\');
                                        const parsedArr = JSON.parse(clean);
                                        if (Array.isArray(parsedArr) && parsedArr.length > 0) {
                                            credits = parseInt(parsedArr[0], 10);
                                        }
                                    }
                                } catch (_) {}

                                // Fallback RPC j7hhxd
                                if (credits === null) {
                                    try {
                                        const reqId = Math.floor(Math.random() * 9000000) + 1000000;
                                        const rpcUrl = (userPrefix || '') + '/_/AiSandboxAngularFrontend/data/batchexecute?rpcids=j7hhxd&hl=vi&_reqid=' + reqId + '&rt=c';
                                        const freqData = JSON.stringify([[["j7hhxd", JSON.stringify([null, 2, [3, 4]]), null, "generic"]]]);
                                        const postBody = 'f.req=' + encodeURIComponent(freqData) + '&at=' + encodeURIComponent(at) + '&';
                                        const creditRes = await window.fetch(rpcUrl, {
                                            method: 'POST',
                                            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=utf-8' },
                                            body: postBody,
                                            credentials: 'include'
                                        });
                                        const bodyStr = await creditRes.text();
                                        const cm = bodyStr.match(/\\[\\s*(\\d{1,7})\\s*,\\s*\\[\\s*null/);
                                        if (cm && cm[1]) credits = parseInt(cm[1], 10);
                                    } catch (_) {}
                                }
                            }

                            return JSON.stringify({ at, proj, credits, userPrefix, fsid, bl });
                        })()
                    `;

                    tabWs.send(JSON.stringify({
                        id: 99,
                        method: 'Runtime.evaluate',
                        params: { expression: evalScript, awaitPromise: true, returnByValue: true }
                    }));
                };

                tabWs.onmessage = (ev) => {
                    try {
                        const data = JSON.parse(ev.data);
                        if (data.id === 99) {
                            clearTimeout(tabTimeout);
                            const raw = data.result?.result?.value;
                            if (raw) {
                                const parsed = JSON.parse(raw);
                                if (parsed.action) {
                                    console.log(`🎯 [FixMode:${name}] Flow Tab Action: ${parsed.action}`);
                                    if (parsed.action === 'clicked_switch_account') {
                                        if (onProgress) onProgress('✅ Đã bấm "Chuyển đổi tài khoản". Đang mở danh sách chọn tài khoản...');
                                    } else if (parsed.action === 'clicked_avatar') {
                                        if (onProgress) onProgress('👤 Đang mở menu tài khoản Google ở góc trên...');
                                    }
                                }
                                if (parsed.at) {
                                    capturedAtToken = parsed.at;
                                    if (parsed.proj) capturedProjectId = parsed.proj;
                                    if (parsed.userPrefix) capturedUserPrefix = parsed.userPrefix;
                                    if (parsed.fsid) capturedFsid = parsed.fsid;
                                    if (parsed.bl) capturedBl = parsed.bl;
                                    if (parsed.credits !== undefined && parsed.credits !== null && !isNaN(parsed.credits)) {
                                        capturedCredits = parsed.credits;
                                    }
                                    console.log(`🔑 [ProfileManager:${name}] CDP Tab Flow: Đã trích xuất token SNlM0e (${capturedAtToken.substring(0, 15)}...), fsid: ${capturedFsid ? capturedFsid.substring(0, 10) + '...' : 'chưa có'}, Project: ${capturedProjectId || 'chưa có'}, UserPrefix: "${capturedUserPrefix}", Số dư: ${capturedCredits !== null ? capturedCredits : 'đang đợi'}`);

                                    // Lấy cookies ngay lập tức để hoàn tất đồng bộ
                                    if (ws && ws.readyState === WebSocket.OPEN) {
                                        ws.send(JSON.stringify({ id: ++reqId, method: 'Storage.getCookies' }));
                                    } else {
                                        fetchJson(`http://127.0.0.1:${port}/json/version`, 1000).then(v => {
                                            if (v && v.webSocketDebuggerUrl) initCdpWebSocket(v.webSocketDebuggerUrl);
                                        }).catch(() => {});
                                    }
                                } else {
                                    console.log(`⏳ [ProfileManager:${name}] Tab Flow đang tải trang, đợi SNlM0e xuất hiện...`);
                                }
                            }
                            safeCloseTab();
                        }
                    } catch (_) {
                        safeCloseTab();
                    }
                };

                tabWs.onerror = safeCloseTab;
                tabWs.onclose = safeCloseTab;
            } catch (_) {
                inspectingFlow = false;
            }
        }
    });
}

/**
 * Tự động mở Chrome để làm mới cookie cho một profile khi cookie bị hết hạn
 */
async function autoRefreshProfileCookie(profileName, options = {}) {
    const isFixMode = Boolean(options?.isFixMode);
    const onProgress = options?.onProgress || null;
    const accs = loadAccounts();
    const acc = accs[profileName];
    if (!acc) return { success: false, error: 'Không tìm thấy Profile' };

    console.log(`\n🔄 [AutoRefresh] Bắt đầu tự động làm mới Cookie cho profile: "${profileName}" (FixMode: ${isFixMode})...`);
    const email = acc.email || '';
    const password = acc.password || '';
    const twoFactorSecret = acc.twoFactorSecret || '';

    // Đọc cài đặt chạy ẩn hay hiện từ settings.json
    let isHeadless = false;
    try {
        const settingsPath = path.join(USER_DIR, 'settings.json');
        if (fs.existsSync(settingsPath)) {
            const st = JSON.parse(fs.readFileSync(settingsPath, 'utf8'));
            if (st.chrome_headless !== undefined) isHeadless = Boolean(st.chrome_headless);
        }
    } catch (_) {}

    // Cập nhật trạng thái syncing
    acc.status = 'syncing';
    saveAccountsData(accs);

    try {
        const result = await launchProfileBrowser({
            name: profileName,
            email,
            password,
            twoFactorSecret,
            proxy: acc.proxy || '',
            isHeadless: isFixMode ? false : isHeadless, // Khi Fix mode, luôn mở trình duyệt thật để người dùng thấy thao tác chuyển tài khoản
            timeoutSeconds: isFixMode ? 300 : 180,
            onProgress,
            isFixMode
        });

        if (result && result.success) {
            console.log(`🎉 [AutoRefresh] Hoàn tất làm mới Cookie cho "${profileName}"!`);
            return { success: true, account: result.account };
        } else {
            console.warn(`⚠️ [AutoRefresh] Không lấy được Cookie mới: ${result ? result.error : 'Unknown'}`);
            const curAccs = loadAccounts();
            if (curAccs[profileName]) {
                curAccs[profileName].status = 'expired';
                saveAccountsData(curAccs);
            }
            return { success: false, error: result ? result.error : 'Không lấy được Cookie mới' };
        }
    } catch (e) {
        console.error(`❌ [AutoRefresh] Lỗi khi làm mới Cookie cho "${profileName}":`, e.message);
        const curAccs = loadAccounts();
        if (curAccs[profileName]) {
            curAccs[profileName].status = 'expired';
            saveAccountsData(curAccs);
        }
        return { success: false, error: e.message };
    }
}

/**
 * Xóa hoàn toàn một Profile: tắt Chrome, xóa sạch thư mục data trên ổ đĩa và xóa khỏi accounts.json
 */
async function deleteProfile(name) {
    if (!name) return { success: false, error: 'Thiếu tên Profile' };
    const cleanName = String(name).trim();
    console.log(`\n🗑️ [ProfileManager] Đang thực hiện xóa Profile: "${cleanName}"...`);

    // 1. Tắt tiến trình trình duyệt nếu đang chạy
    if (activeBrowserProcesses[cleanName]) {
        try {
            console.log(`🛑 [ProfileManager] Đang tắt trình duyệt của profile "${cleanName}" (PID: ${activeBrowserProcesses[cleanName].pid})...`);
            activeBrowserProcesses[cleanName].kill('SIGTERM');
        } catch (_) {}
        try {
            spawn('taskkill', ['/pid', String(activeBrowserProcesses[cleanName].pid), '/f', '/t'], { stdio: 'ignore' });
        } catch (_) {}
        delete activeBrowserProcesses[cleanName];
    }
    clearLiveStatus(cleanName);
    delete currentSyncResolvers[cleanName];

    try {
        const { clearAccountCache } = require('./utils');
        if (clearAccountCache) clearAccountCache(cleanName);
    } catch (_) {}

    // 2. Tìm key trong accounts.json và XÓA ĐỒNG BỘ NGAY LẬP TỨC
    const accs = loadAccounts(true);
    let matchedKey = null;
    if (accs[cleanName]) {
        matchedKey = cleanName;
    } else {
        const lower = cleanName.toLowerCase();
        matchedKey = Object.keys(accs).find(k => k.trim().toLowerCase() === lower);
    }

    let profileDirPath = '';
    let hadInAccounts = false;
    if (matchedKey) {
        if (accs[matchedKey]?.profileDir) {
            profileDirPath = accs[matchedKey].profileDir;
        }
        delete accs[matchedKey];
        saveAccountsData(accs, true); // Ghi đồng bộ tức thì xuống ổ cứng
        hadInAccounts = true;
        console.log(`✅ [ProfileManager] Đã xóa thông tin profile "${matchedKey}" khỏi accounts.json.`);
    }

    // 3. Xóa thư mục User Data Dir của profile trên đĩa
    const targets = new Set();
    targets.add(path.join(PROFILES_DIR, cleanName));
    targets.add(path.join(PROFILES_DIR, cleanName.replace(/[^a-zA-Z0-9_\u00C0-\u024F\u1EA0-\u1EF9-]/g, '_')));
    if (matchedKey) {
        targets.add(path.join(PROFILES_DIR, matchedKey));
        targets.add(path.join(PROFILES_DIR, matchedKey.replace(/[^a-zA-Z0-9_\u00C0-\u024F\u1EA0-\u1EF9-]/g, '_')));
    }
    if (profileDirPath) targets.add(profileDirPath);

    let deletedFolder = false;
    for (const p of targets) {
        if (fs.existsSync(p)) {
            console.log(`📁 [ProfileManager] Đang xóa thư mục dữ liệu trên ổ đĩa: "${p}"`);
            let removed = false;
            try {
                fs.rmSync(p, { recursive: true, force: true, maxRetries: 2, retryDelay: 100 });
                removed = !fs.existsSync(p);
            } catch (_) {}

            if (!removed && fs.existsSync(p)) {
                try {
                    spawn('cmd', ['/c', 'rd', '/s', '/q', p], { stdio: 'ignore' });
                    deletedFolder = true;
                } catch (_) {}
            } else if (removed) {
                deletedFolder = true;
            }
        }
    }

    return {
        success: true,
        name: cleanName,
        deletedFolder,
        deletedAccount: hadInAccounts,
        message: `Đã xóa profile "${cleanName}" thành công.`
    };
}

/**
 * Mở trình duyệt Chrome với profile và proxy chỉ định để người dùng tự test trực tiếp trên web Google Flow
 * Không tự đóng sau khi lấy cookie, giữ nguyên cho user thao tác
 */
async function openTestBrowser(profileName, options = {}) {
    if (!profileName) throw new Error('Thiếu tên Profile');
    const cleanName = String(profileName).trim();
    if (options.debug && !activeBrowserPorts.has(cleanName)) {
        try { const info = JSON.parse(fs.readFileSync(path.join(getSafeProfileDir(cleanName), 'debug-port.json'), 'utf8')); if (Number.isInteger(info.port)) activeBrowserPorts.set(cleanName, info.port); } catch (_) {}
    }
    if (options.debug && activeBrowserPorts.has(cleanName)) {
        const port = activeBrowserPorts.get(cleanName);
        try { await fetchJson(`http://127.0.0.1:${port}/json/version`, 1000); return { success: true, name: cleanName, port }; } catch (_) { activeBrowserPorts.delete(cleanName); }
    }
    const browserExe = findBrowserExecutable();
    if (!browserExe) {
        throw new Error('Không tìm thấy Google Chrome hoặc Microsoft Edge trên máy tính. Vui lòng cài đặt Google Chrome!');
    }

    // Đóng tiến trình cũ của profile này nếu đang chạy để không bị lock database Chrome
    if (activeBrowserProcesses[cleanName]) {
        try {
            activeBrowserProcesses[cleanName].kill('SIGTERM');
        } catch (_) {}
        delete activeBrowserProcesses[cleanName];
        await new Promise(r => setTimeout(r, 600));
    }

    const profileDir = getSafeProfileDir(cleanName);

    // Xóa file lock cũ nếu có
    for (const lock of ['SingletonLock', 'SingletonSocket', 'DevToolsActivePort']) {
        try {
            const p = path.join(profileDir, lock);
            if (fs.existsSync(p)) fs.unlinkSync(p);
        } catch (_) {}
    }

    // Tự động xóa lịch sử duyệt web và cache rác (Ctrl + H) trước khi mở Chrome test
    cleanBrowsingData(profileDir);

    // Làm sạch trạng thái exit trong Preferences để Chrome không hiện popup "Restore pages?"
    const prefsPath = path.join(profileDir, 'Default', 'Preferences');
    if (fs.existsSync(prefsPath)) {
        try {
            const prefs = JSON.parse(fs.readFileSync(prefsPath, 'utf8'));
            if (prefs.profile) {
                prefs.profile.exit_type = 'Normal';
                prefs.profile.exited_cleanly = true;
            }
            fs.writeFileSync(prefsPath, JSON.stringify(prefs));
        } catch (_) {}
    }

    // Lấy proxy riêng của profile này nếu có
    const accs = loadAccounts();
    const acc = accs[cleanName] || {};
    const proxyInfo = parseProxyString(acc.proxy);

    const cleanProfileDir = getCleanPath(profileDir);
    const args = [
        `--user-data-dir=${cleanProfileDir}`,
        '--profile-directory=Default',
        '--disable-blink-features=AutomationControlled',
        '--no-first-run',
        '--no-default-browser-check',
        '--disable-search-engine-choice-screen',
        '--disable-features=Translate,OptimizationGuideModelDownloading,OptimizationHintsUI,PrivacySandboxSettings4',
        '--password-store=basic',
        '--lang=vi-VN,vi,en-US,en',
        '--window-size=1280,900'
    ];

    let testPort = await getAvailablePort(18000 + Math.floor(Math.random() * 10000));
    if (testPort) args.push(`--remote-debugging-port=${testPort}`);
    if (proxyInfo && proxyInfo.chromeFlag) {
        args.push(`--proxy-server=${proxyInfo.chromeFlag}`);
        console.log(`🌐 [TestChrome:${cleanName}] Áp dụng Proxy: ${proxyInfo.chromeFlag}`);
        if (proxyInfo.username && !testPort) {
            testPort = 18000 + Math.floor(Math.random() * 10000);
            args.push(`--remote-debugging-port=${testPort}`);
        }
    }

    if (options.restoreSession) args.push('--restore-last-session');
    args.push(options.url || 'https://flow.google.com/?pli=1');

    console.log(`🚀 [TestChrome] Khởi động Chrome cho profile "${cleanName}" (Proxy: ${proxyInfo ? proxyInfo.chromeFlag : 'Trực tiếp'})...`);
    const child = spawn(browserExe, args, {
        detached: true,
        stdio: 'ignore'
    });
    child.unref();

    activeBrowserProcesses[cleanName] = child;
    if (testPort) activeBrowserPorts.set(cleanName, testPort);
    if (testPort) fs.writeFileSync(path.join(profileDir, 'debug-port.json'), JSON.stringify({ port: testPort }));
    child.on('exit', () => {
        if (activeBrowserProcesses[cleanName] === child) {
            delete activeBrowserProcesses[cleanName];
        }
    });

    if (testPort && proxyInfo && proxyInfo.username) {
        // Tự động điền Proxy Authentication khi Chrome yêu cầu
        (async () => {
            for (let i = 0; i < 20; i++) {
                await new Promise(r => setTimeout(r, 800));
                if (child.killed || child.exitCode !== null) break;
                try {
                    const versionInfo = await fetchJson(`http://127.0.0.1:${testPort}/json/version`, 1000);
                    if (versionInfo && versionInfo.webSocketDebuggerUrl) {
                        const ws = new WebSocket(versionInfo.webSocketDebuggerUrl);
                        let reqId = 1;
                        ws.on('open', () => {
                            ws.send(JSON.stringify({ id: ++reqId, method: 'Fetch.enable', params: { handleAuthRequests: true } }));
                        });
                        ws.on('message', (ev) => {
                            try {
                                const msg = JSON.parse(ev);
                                if (msg.method === 'Fetch.authRequired') {
                                    ws.send(JSON.stringify({
                                        id: ++reqId,
                                        method: 'Fetch.continueWithAuth',
                                        params: {
                                            requestId: msg.params?.requestId,
                                            authChallengeResponse: {
                                                response: 'ProvideCredentials',
                                                username: proxyInfo.username,
                                                password: proxyInfo.password
                                            }
                                        }
                                    }));
                                }
                            } catch (_) {}
                        });
                        break;
                    }
                } catch (_) {}
            }
        })().catch(() => {});
    }

    return {
        success: true,
        name: cleanName,
        port: testPort,
        message: `Đã mở Chrome cho profile "${cleanName}". Bạn hãy thử tạo video/ảnh trên trình duyệt để kiểm tra!`
    };
}

// Dọn dẹp các thư mục rác / test tạm trong data/profiles nếu có
function cleanupOrphanProfileDirs() {
    try {
        if (fs.existsSync(PROFILES_DIR)) {
            const dirs = fs.readdirSync(PROFILES_DIR);
            for (const d of dirs) {
                if (d.startsWith('test_') || d === 'test') {
                    const fullP = path.join(PROFILES_DIR, d);
                    try {
                        fs.rmSync(fullP, { recursive: true, force: true });
                        console.log(`🧹 [ProfileManager] Đã dọn dẹp thư mục tạm: "${d}"`);
                    } catch (_) {}
                }
            }
        }
    } catch (_) {}
}

// Khởi động tool: reset trạng thái 'syncing' và dọn thư mục test rác
try {
    cleanupOrphanProfileDirs();
    const _accs = loadAccounts();
    let _changed = false;
    for (const k of Object.keys(_accs)) {
        if (_accs[k] && _accs[k].status === 'syncing') {
            _accs[k].status = (_accs[k].cookie && _accs[k].token) ? 'expired' : 'unauth';
            _changed = true;
        }
    }
    if (_changed) saveAccountsData(_accs);
} catch (_) {}

// Mở Chrome profile để user đăng nhập TK phụ → warm-up session fix lỗi UNUSUAL_ACTIVITY
async function openFixErrorBrowser(profileName) {
    if (!profileName) throw new Error('Thiếu tên Profile');
    const cleanName = String(profileName).trim();
    const browserExe = findBrowserExecutable();
    if (!browserExe) {
        throw new Error('Không tìm thấy Google Chrome. Vui lòng cài Google Chrome!');
    }

    // Đóng tiến trình cũ nếu đang chạy
    if (activeBrowserProcesses[cleanName]) {
        try { activeBrowserProcesses[cleanName].kill('SIGTERM'); } catch (_) {}
        delete activeBrowserProcesses[cleanName];
        await new Promise(r => setTimeout(r, 600));
    }

    const profileDir = getSafeProfileDir(cleanName);

    // Xóa file lock
    for (const lock of ['SingletonLock', 'SingletonSocket', 'DevToolsActivePort']) {
        try {
            const p = path.join(profileDir, lock);
            if (fs.existsSync(p)) fs.unlinkSync(p);
        } catch (_) {}
    }

    // Tự động xóa sạch lịch sử duyệt web & cache rác (Ctrl + H) trước khi mở Chrome fix lỗi
    cleanBrowsingData(profileDir);

    // Xóa exit_type để Chrome không hiện popup restore
    const prefsPath = path.join(profileDir, 'Default', 'Preferences');
    if (fs.existsSync(prefsPath)) {
        try {
            const prefs = JSON.parse(fs.readFileSync(prefsPath, 'utf8'));
            if (prefs.profile) { prefs.profile.exit_type = 'Normal'; prefs.profile.exited_cleanly = true; }
            fs.writeFileSync(prefsPath, JSON.stringify(prefs));
        } catch (_) {}
    }

    const accs = loadAccounts();
    const acc = accs[cleanName] || {};
    const proxyInfo = parseProxyString(acc.proxy);

    const cleanProfileDir = getCleanPath(profileDir);
    const args = [
        `--user-data-dir=${cleanProfileDir}`,
        '--profile-directory=Default',
        '--disable-blink-features=AutomationControlled',
        '--no-first-run',
        '--no-default-browser-check',
        '--disable-search-engine-choice-screen',
        '--disable-features=Translate,OptimizationGuideModelDownloading,OptimizationHintsUI,PrivacySandboxSettings4',
        '--password-store=basic',
        '--lang=vi-VN,vi,en-US,en',
        '--window-size=1280,900',
        // Mở đồng thời 2 tab: accounts.google.com (login TK phụ) và flow.google.com
        'https://accounts.google.com/ServiceLogin',
        'https://flow.google.com/?pli=1'
    ];

    if (proxyInfo && proxyInfo.chromeFlag) {
        args.splice(args.length - 2, 0, `--proxy-server=${proxyInfo.chromeFlag}`);
    }

    console.log(`🔥 [FixError] Mở Chrome fix lỗi cho profile "${cleanName}"...`);
    const child = spawn(browserExe, args, { detached: true, stdio: 'ignore' });
    child.unref();

    activeBrowserProcesses[cleanName] = child;
    child.on('exit', () => {
        if (activeBrowserProcesses[cleanName] === child) delete activeBrowserProcesses[cleanName];
    });

    return { success: true, message: `Đã mở Chrome fix lỗi cho profile "${cleanName}"` };
}

module.exports = {
    generateTOTP,
    findBrowserExecutable,
    getSafeProfileDir,
    cleanBrowsingData,
    verifyFlowCookie,
    launchProfileBrowser,
    openTestBrowser,
    openFixErrorBrowser,
    autoRefreshProfileCookie,
    syncProfileFix: (name, onProgress) => autoRefreshProfileCookie(name, { isFixMode: true, onProgress }),
    deleteProfile,
    handleExtensionSync,
    getLiveStatus,
    loadAccounts,
    saveAccountsData
};

