require('./zstdPolyfill');
// Keep file/image work responsive when this server is started directly or by PM2.
const os = require('os');
const logicalCores = typeof os.availableParallelism === 'function'
    ? os.availableParallelism()
    : os.cpus().length;
process.env.UV_THREADPOOL_SIZE = process.env.UV_THREADPOOL_SIZE
    || String(Math.min(64, Math.max(8, logicalCores * 2)));

// Ensure UTF-8 Console encoding on Windows
if (process.platform === 'win32' && !process.env.UTF8_CHCP_DONE) {
    process.env.UTF8_CHCP_DONE = '1';
    try {
        require('child_process').execSync('chcp 65001>nul', { stdio: 'ignore' });
    } catch (_) {}
}

const express = require('express');
const cors = require('cors');
const bodyParser = require('body-parser');
const cookieParser = require('cookie-parser');
const path = require('path');
const fs = require('fs');
const axios = require('axios');
const { v4: uuidv4 } = require('uuid');

const {
    BASE_DIR, WRITE_DIR, DATA_DIR, USER_DIR, DEFAULT_DOWNLOAD_DIR, TEMP_VIDEO_DIR,
    COMMON_HEADERS, setSeleniumFetcher, getSeleniumFetcher, getCaptchaTokenFromService, resetCaptchaService,
    logDebug, naturalSort,
    getAccounts, saveAccounts, getSettings, saveSettings,
    getAccountType, getCookie, getToken, fetchTokenFromCookie, getHeaders,
    syncCookiesFromResponse, getFlowSession, createFlowProject, executeFlowRpc, getCreditStatusLogic, clearAccountCache,
    sanitizeMediaId, decodeGoogleOpaqueToken, safeGetVideoUrl,
    resolveLabsRedirect, downloadVideoToLocal, resolveVideoUrl,
    processImageForUpload, imageFileToBase64,
    getRecentLogs, METRICS
} = require('./utils');

const {
    SYSTEM_STATE, checkStop, resetStopLogic, stopAllLogic, handleApiError, retryRequest,
    pollVideoResult, pollMediaResult, pollMultipleVideoResults, pollFlowVideo,
    uploadImageLogic, uploadImageBananaProLogic, uploadImageForVideoLogic, videoUploadLogic,
    generateProImageLogic,
    generateVideoLogic
} = require('./logic');
const { launchProfileBrowser, openTestBrowser, openFixErrorBrowser, autoRefreshProfileCookie,
    syncProfileFix, deleteProfile, handleExtensionSync, getLiveStatus } = require('./profileManager');

const app = express();
const generationQueue = require('./generationQueue');
require('./studioLimits').initialize(generationQueue, Object.values(getAccounts()).filter(p => ['pro', 'ultra'].includes(p.type)).length);
require('./adminDebug').install(app, { queue: generationQueue, metrics: METRICS, getFetcher: getSeleniumFetcher });
app.use(require('./requestTiming').stampRequest);

app.use(cors());
app.use(require('./apiIngress').logger);
require('./apiAuth').installAuth(app);
app.use(bodyParser.json({ limit: '500mb' }));
app.use(bodyParser.urlencoded({ limit: '500mb', extended: true }));
app.use(cookieParser());
app.use(require('./studioScope').middleware(getAccounts));
app.use(require('./jobDiagnostics').middleware);
require('./studioRoutes').install(app);
require('./promptImport').install(app);
require('./referenceFolder').install(app, { getDialog: () => electronDialogHandler });
require('./projectScanner').install(app, { getDialog: () => electronDialogHandler, dataDir: DATA_DIR });
require('./projectReferences').install(app);
require('./projectScenes').install(app);
require('./projectErrors').install(app);
require('./claudeAnalyzer').install(app);
require('./analysisBook').install(app);
require('./accountPool').install(app);
app.post('/api/studio/export-errors', (req, res) => {
    // Builds the failed-scene list as a real .xlsx so Vietnamese text opens correctly in Excel.
    const rows = Array.isArray(req.body?.rows) ? req.body.rows.slice(0, 20000) : [];
    if (!rows.length || !rows.every(r => Array.isArray(r))) return res.status(400).json({ success: false, error: 'Không có dữ liệu để xuất.' });
    const XLSX = require('xlsx'), book = XLSX.utils.book_new(), sheet = XLSX.utils.aoa_to_sheet(rows.map(r => r.map(v => v == null ? '' : typeof v === 'number' ? v : String(v).slice(0, 32000))));
    sheet['!cols'] = rows[0].map((_, i) => ({ wch: [8, 18, 12, 26, 30, 18, 16, 40, 60, 80][i] || 20 }));
    XLSX.utils.book_append_sheet(book, sheet, 'Cảnh lỗi');
    res.json({ success: true, base64: XLSX.write(book, { type: 'base64', bookType: 'xlsx' }) });
});
app.use(require('./creditPolicy').middleware(getAccounts));
// Overall limit = per-account threads x accounts; refresh before admission counts slots.
app.use((req, res, next) => { if (req.method === 'POST' && req.path === '/api/generation-jobs') require('./studioLimits').sync(generationQueue, Object.values(getAccounts()).filter(p => ['pro', 'ultra'].includes(p.type)).length); next(); });
app.use(require('./ipConcurrency').createGuard(generationQueue, getAccounts));

// Serve static frontend assets
const PUBLIC_DIR = path.join(__dirname, 'public');
app.use(express.static(PUBLIC_DIR));

// Bridge to Electron native dialogs when available
let electronDialogHandler = null;
let electronOpenFolderHandler = null;
let electronOpenProfileWindowHandler = null;

function setElectronHandlers(handlers) {
    if (handlers.dialog) electronDialogHandler = handlers.dialog;
    if (handlers.openFolder) electronOpenFolderHandler = handlers.openFolder;
    if (handlers.openProfileWindow) electronOpenProfileWindowHandler = handlers.openProfileWindow;
}

// ==========================================
// 1. FRONTEND & AUTH ROUTES
// ==========================================
app.get('/', (req, res) => {
    const indexPath = path.join(PUBLIC_DIR, 'index.html');
    if (fs.existsSync(indexPath)) {
        res.sendFile(indexPath);
    } else {
        res.send("AutoViralX Electron Backend Ready");
    }
});

app.get('/api/health', (req, res) => {
    return res.json({ status: 'ok', uptime: process.uptime(), pid: process.pid });
});

app.post('/api/auth/login', (req, res) => {
    try {
        const { email, password } = req.body || {};
        if (email === '1' && password === '1') {
            return res.json({
                success: true,
                token: 'offline_token_tk_mk',
                user: { email, name: 'Local User' }
            });
        }
        return res.status(401).json({
            success: false,
            message: 'Tài khoản hoặc mật khẩu không đúng (Vui lòng dùng 1 / 1)'
        });
    } catch (e) {
        return res.status(500).json({ success: false, message: 'Lỗi đăng nhập' });
    }
});

app.get('/api/profiles/live-status', (req, res) => {
    res.json({ success: true, status: getLiveStatus() });
});

// ==========================================
// 4. PROFILES & ACCOUNTS MANAGEMENT
// ==========================================
app.get('/api/profiles', (req, res) => {
    res.setHeader('Cache-Control', 'no-store, no-cache, must-revalidate, proxy-revalidate');
    res.setHeader('Pragma', 'no-cache');
    res.setHeader('Expires', '0');
    res.json(getAccounts());
});

const projectCreationPromises = new Map();
const uploadLibrary = require('./uploadLibrary');
app.get('/api/uploads', (req, res) => {
    const account = getAccounts()[req.query.acc];
    if (!account) return res.status(400).json({ success: false, error: 'Profile không tồn tại' });
    const project = account.projectId;
    const files = project ? uploadLibrary.list(req.query.acc, project).map(item => ({ mediaId: item.mediaId, type: item.type, name: item.name, createdAt: item.createdAt, url: `/api/uploads/asset?acc=${encodeURIComponent(req.query.acc)}&project=${encodeURIComponent(project)}&id=${encodeURIComponent(item.mediaId)}` })) : [];
    res.json({ success: true, projectId: project, files });
});
app.get('/api/uploads/asset', (req, res) => {
    if (!getAccounts()[req.query.acc]) return res.sendStatus(404);
    const file = uploadLibrary.asset(req.query.acc, req.query.project, req.query.id);
    if (!file) return res.sendStatus(404);
    res.sendFile(file);
});
app.post('/api/uploads/reset', (req, res) => {
    const accounts = getAccounts();
    const names = req.body?.acc === '__multi__' ? Object.keys(accounts).filter(name => (accounts[name].type || 'normal') === req.body.tier) : [req.body?.acc];
    for (const name of names) if (accounts[name]) accounts[name].uploadRevision = uuidv4();
    saveAccounts(accounts, true);
    res.json({ success: true });
});
app.post('/api/profiles/new-project', async (req, res) => {
    const name = req.body?.name;
    if (!name || !getAccounts()[name]) return res.status(400).json({ success: false, error: 'Profile không tồn tại' });
    if (req.body.tier && (!['normal', 'pro', 'ultra'].includes(req.body.tier) || (getAccounts()[name].type || 'normal') !== req.body.tier)) return res.status(400).json({ success: false, error: 'Tài khoản không thuộc nhóm đang tạo project' });
    if ((METRICS.inflightByAcc[name] || 0) > 0) return res.status(409).json({ success: false, error: 'Tài khoản đang tạo, hãy đợi hoàn tất trước khi đổi project' });
    try {
        const account = getAccounts()[name];
        if (req.body.automatic && account.projectForNextBatch && account.projectId) {
            account.projectForNextBatch = false;
            saveAccounts(getAccounts(), true);
            return res.json({ success: true, projectId: account.projectId, projects: account.projects || [] });
        }
        if (!projectCreationPromises.has(name)) projectCreationPromises.set(name, (async () => {
            const session = await getFlowSession(name);
            const id = await createFlowProject(name, session);
            if (!id) throw new Error('Không tạo được project mới trên Google Flow');
            return id;
        })().finally(() => projectCreationPromises.delete(name)));
        const projectId = await projectCreationPromises.get(name);
        getAccounts()[name].projectForNextBatch = !req.body.automatic;
        saveAccounts(getAccounts(), true);
        return res.json({ success: true, projectId, projects: getAccounts()[name].projects || [] });
    } catch (error) { return res.json({ success: false, error: handleApiError(error) }); }
});
app.post('/api/profiles/check-all-credits', async (req, res) => {
    const accounts = getAccounts();
    const tier = req.body?.tier;
    if (tier && !['normal', 'pro', 'ultra'].includes(tier)) return res.status(400).json({ success: false, error: 'Nhóm tài khoản không hợp lệ' });
    const names = Object.keys(accounts).filter(name => name !== '__multi__' && (!tier || (accounts[name].type || 'normal') === tier));
    const results = new Array(names.length);
    let cursor = 0;
    const workerCount = Math.min(3, Math.max(1, names.length));

    const checkWorker = async () => {
        while (true) {
            const index = cursor++;
            if (index >= names.length) return;
            const name = names[index];
            try {
                const data = await getCreditStatusLogic(name, true, true);
                const credits = Number(data.credits) || 0;
                results[index] = {
                    name,
                    credits,
                    state: credits > 0 ? 'has_credit' : 'no_credit'
                };
            } catch (error) {
                const message = String(error && error.message ? error.message : error);
                const expired = /401|403|COOKIE|TOKEN HET HAN|UNAUTHORIZED|CHƯA ĐĂNG NHẬP/i.test(message);
                results[index] = {
                    name,
                    credits: 0,
                    state: expired ? 'expired' : 'error',
                    error: handleApiError(error)
                };
            }
        }
    };

    await Promise.all(Array.from({ length: workerCount }, checkWorker));

    const freshAccounts = getAccounts();
    results.forEach(item => {
        if (!item || !freshAccounts[item.name]) return;
        freshAccounts[item.name].credits = item.credits;
        if (item.state === 'expired') freshAccounts[item.name].status = 'expired';
        else if (item.state === 'no_credit') freshAccounts[item.name].status = 'no_credit';
        else if (item.state === 'has_credit') freshAccounts[item.name].status = 'ready';
    });
    saveAccounts(freshAccounts);

    const summary = {
        total: results.length,
        withCredit: results.filter(item => item && item.state === 'has_credit').length,
        noCredit: results.filter(item => item && item.state === 'no_credit').length,
        expired: results.filter(item => item && item.state === 'expired').length,
        errors: results.filter(item => item && item.state === 'error').length
    };
    return res.json({ success: true, summary, accounts: results });
});

app.post('/api/profiles/sync-from-extension', (req, res) => {
    // Cho phép Chrome extension (chrome-extension://*) gọi tới không bị CORS chặn
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'POST, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
    if (req.method === 'OPTIONS') return res.sendStatus(204);
    try {
        const result = handleExtensionSync(req.body);
        console.log(`[Server] /api/profiles/sync-from-extension <- Extension: profile="${result.profile || 'unknown'}", success=${result.success}`);
        return res.json(result);
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.options('/api/profiles/sync-from-extension', (req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'POST, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
    return res.sendStatus(204);
});

app.post('/api/profiles/save', (req, res) => {
    try {
        const { email, password, twoFactorSecret, type, proxy } = req.body || {};
        const name = require('./profileIdentity').profileName(req.body.name, type || 'normal');
        if (!name) return res.status(400).json({ success: false, error: 'Thiếu tên Profile' });
        clearAccountCache(name);
        const accs = getAccounts();
        const existing = accs[name] || {};
        const emailChanged = existing.email && email && existing.email.trim().toLowerCase() !== email.trim().toLowerCase();

        accs[name] = {
            ...existing,
            name,
            email: (email !== undefined && email !== '') ? email : (existing.email || ''),
            password: (password !== undefined && password !== '') ? password : (existing.password || ''),
            twoFactorSecret: (twoFactorSecret !== undefined && twoFactorSecret !== '') ? twoFactorSecret : (existing.twoFactorSecret || ''),
            proxy: proxy !== undefined ? proxy.trim() : (existing.proxy || ''),
            type: type || existing.type || 'normal',
            status: emailChanged ? 'unauthenticated' : (existing.status || (existing.cookie ? 'ready' : 'unauthenticated')),
            cookie: emailChanged ? '' : (existing.cookie || ''),
            token: emailChanged ? '' : (existing.token || ''),
            credits: emailChanged ? 0 : (existing.credits !== undefined ? existing.credits : 0),
            expires: emailChanged ? 'Chưa đồng bộ' : (existing.expires || 'Chưa đồng bộ')
        };
        saveAccounts(accs, true);
        return res.json({ success: true, profile: accs[name] });
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/profiles/login', async (req, res) => {
    try {
        const { email, password, twoFactorSecret, type, proxy, isHeadless } = req.body || {};
        const name = require('./profileIdentity').profileName(req.body.name, type || 'normal');
        if (!name) return res.status(400).json({ success: false, error: 'Thiếu tên Profile' });

        const settings = getSettings();
        const effectiveHeadless = isHeadless !== undefined ? Boolean(isHeadless) : Boolean(settings.chrome_headless);

        const accs = getAccounts();
        const existing = accs[name] || {};
        accs[name] = {
            ...existing,
            name,
            email: (email !== undefined && email !== '') ? email : (existing.email || ''),
            password: (password !== undefined && password !== '') ? password : (existing.password || ''),
            twoFactorSecret: (twoFactorSecret !== undefined && twoFactorSecret !== '') ? twoFactorSecret : (existing.twoFactorSecret || ''),
            proxy: proxy !== undefined ? proxy.trim() : (existing.proxy || ''),
            type: type || existing.type || 'normal',
            status: 'syncing'
        };
        saveAccounts(accs);

        const result = await launchProfileBrowser({
            name,
            email: accs[name].email,
            password: accs[name].password,
            twoFactorSecret: accs[name].twoFactorSecret,
            proxy: accs[name].proxy,
            isHeadless: effectiveHeadless,
            timeoutSeconds: 300
        });

        if (result && result.success) {
            const freshAccs = getAccounts();
            return res.json({ success: true, account: freshAccs[name] });
        } else {
            const freshAccs = getAccounts();
            if (freshAccs[name]) {
                freshAccs[name].status = 'expired';
                saveAccounts(freshAccs);
            }
            return res.json({ success: false, error: result ? result.error : 'Không lấy được Cookie từ Google Flow.' });
        }
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/profiles/sync', async (req, res) => {
    try {
        const name = req.body?.name;
        if (!name) return res.status(400).json({ success: false, error: 'Thiếu tên Profile' });
        const result = await autoRefreshProfileCookie(name);
        return res.json(result);
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/profiles/sync-fix', async (req, res) => {
    try {
        const name = req.body?.name;
        if (!name) return res.status(400).json({ success: false, error: 'Thiếu tên Profile' });
        const result = await syncProfileFix(name);
        return res.json(result);
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/profiles/open-test', async (req, res) => {
    try {
        const name = req.body?.name;
        if (!name) return res.status(400).json({ success: false, error: 'Thiếu tên Profile' });
        const result = await openTestBrowser(name);
        return res.json(result);
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/profiles/fix-error', async (req, res) => {
    try {
        const name = req.body?.name;
        if (!name) return res.status(400).json({ success: false, error: 'Thiếu tên Profile' });
        const result = await openFixErrorBrowser(name);
        return res.json(result);
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/open-profile-window', (req, res) => {
    try {
        const profile = req.body?.profile;
        if (!profile) return res.status(400).json({ success: false, error: 'Thiếu tên Profile' });
        if (electronOpenProfileWindowHandler) {
            electronOpenProfileWindowHandler(profile);
            return res.json({ success: true, mode: 'electron' });
        }
        return res.json({ success: true, mode: 'web', url: `/?profile=${encodeURIComponent(profile)}` });
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/profiles/reset-session', async (req, res) => {
    try {
        const name = req.body?.name;
        const profileManager = require('./profileManager');
        if (name) {
            clearAccountCache(name);
            try {
                const pDir = profileManager.getSafeProfileDir(name);
                profileManager.cleanBrowsingData(pDir);
            } catch (_) {}
        } else {
            try {
                const accounts = profileManager.loadAccounts();
                for (const accName of Object.keys(accounts)) {
                    clearAccountCache(accName);
                    try {
                        const pDir = profileManager.getSafeProfileDir(accName);
                        profileManager.cleanBrowsingData(pDir);
                    } catch (_) {}
                }
            } catch (_) {}
        }
        await resetCaptchaService(true);
        return res.json({ success: true, message: `Đã xóa sạch cache & lịch sử duyệt web (Ctrl+H) cho "${name || 'toàn bộ'}" và làm mới Captcha thành công!` });
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.delete('/api/profiles/:name', async (req, res) => {
    try {
        const rawName = req.params.name;
        const name = decodeURIComponent(rawName || '').trim();
        if (!name) return res.status(400).json({ success: false, error: 'Thiếu tên Profile' });
        clearAccountCache(name);
        const result = await deleteProfile(name);
        return res.json(result);
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.get('/api/accounts', (req, res) => {
    res.json(getAccounts());
});

app.post('/api/accounts', async (req, res) => {
    try {
        const data = req.body || {};
        data.name = require('./profileIdentity').profileName(data.name, data.type || 'normal');
        const accs = getAccounts();
        const accData = {
            token: data.token || '',
            type: data.type || 'normal'
        };

        const cookieStr = data.cookie;
        if (cookieStr) {
            accData.cookie = cookieStr;
            try {
                fs.writeFileSync(path.join(WRITE_DIR, 'cookie.txt'), cookieStr, 'utf8');
            } catch (e) {}

            accs[data.name] = accData;
            saveAccounts(accs);

            // Auto fetch session & credits
            try {
                const sess = await getFlowSession(data.name);
                if (sess && sess.at) {
                    const creditData = await getCreditStatusLogic(data.name);
                    accData.credits = creditData.credits || 0;
                    accData.token = sess.at;
                    accData.expires = "Google Flow (Hoạt động)";
                }
            } catch (e) {
                try {
                    const h = { ...COMMON_HEADERS, 'Cookie': cookieStr };
                    const r = await axios.get('https://labs.google/fx/api/auth/session', { headers: h, timeout: 5000 });
                    if (r.status === 200 && r.data) {
                        const tok = r.data.accessToken || r.data.access_token || r.data.token;
                        if (tok) accData.token = tok;
                        if (r.data.expires) accData.expires = r.data.expires;
                    }
                } catch (ex) {}
            }
        }

        accs[data.name] = accData;
        saveAccounts(accs);
        return res.json({ success: true, account: accData });
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

app.delete('/api/accounts/:name', (req, res) => {
    const accs = getAccounts();
    if (accs[req.params.name]) {
        delete accs[req.params.name];
        saveAccounts(accs);
        return res.json({ success: true });
    }
    return res.json({ success: false, error: 'Account not found' });
});

app.post('/api/accounts/:name/cookie', (req, res) => {
    const accs = getAccounts();
    const name = req.params.name;
    if (!accs[name]) return res.status(404).json({ success: false, error: 'Account not found' });

    const cookieVal = req.body?.cookie || '';
    clearAccountCache(name);
    if (typeof accs[name] === 'object') {
        accs[name].cookie = cookieVal;
    } else {
        accs[name] = { token: accs[name], type: 'normal', cookie: cookieVal };
    }
    saveAccounts(accs);
    return res.json({ success: true });
});

app.post('/api/accounts/:name/refresh-token', async (req, res) => {
    const name = req.params.name;
    const cookieStr = req.body?.cookie;
    if (!cookieStr) return res.status(400).json({ success: false, error: 'Vui lòng dán Cookie vào trước' });

    const accs = getAccounts();
    if (accs[name] && typeof accs[name] === 'object') {
        accs[name].cookie = cookieStr;
        saveAccounts(accs);
    }
    try {
        fs.writeFileSync(path.join(WRITE_DIR, 'cookie.txt'), cookieStr, 'utf8');
    } catch (e) {}

    // Check Google Flow session
    try {
        const sess = await getFlowSession(name);
        if (sess && sess.at) {
            const creditData = await getCreditStatusLogic(name);
            const resData = {
                token: `Flow Session (${creditData.credits} credits)`,
                expires: "Đang hoạt động trên Google Flow",
                credits: creditData.credits
            };
            return res.json({ success: true, account: resData });
        }
    } catch (e) {
        logDebug(`Flow refresh error for ${name}: ${e.message}`);
    }

    // Fallback VideoFX
    try {
        const h = { ...COMMON_HEADERS, 'Cookie': cookieStr };
        const r = await axios.get('https://labs.google/fx/api/auth/session', { headers: h, timeout: 5000 });
        if (r.status === 200 && r.data) {
            const tok = r.data.accessToken || r.data.access_token || r.data.token;
            return res.json({
                success: true,
                account: { token: tok || '', expires: r.data.expires || '' }
            });
        }
    } catch (e) {}

    return res.status(400).json({
        success: false,
        error: 'Cookie không hợp lệ hoặc đã hết hạn (Không thể kết nối tới Google Flow)'
    });
});

app.get('/api/recent-logs', (req, res) => {
    const sinceId = parseInt(req.query.since) || 0;
    return res.json({ success: true, logs: getRecentLogs(sinceId) });
});

app.all('/api/check-credits', async (req, res) => {
    const acc = req.query.acc || req.body?.acc;
    if (!acc || acc === '__multi__') {
        return res.json({ success: false, error: 'Chưa chọn profile cụ thể' });
    }
    if (!getAccounts()[acc]) return res.json({ success: false, error: 'Profile không tồn tại: ' + acc });

    try {
        // RPC credit vẫn lấy số dư mới; không cần phá session cache đang được
        // các worker tạo ảnh dùng chung.
        const data = await getCreditStatusLogic(acc, req.query.force === '1', true);
        const accounts = getAccounts();
        if (accounts[acc]) {
            accounts[acc].credits = data.credits;
            accounts[acc].status = Number(data.credits) > 0 ? 'ready' : 'no_credit';
            saveAccounts(accounts);
        }
        return res.json({ success: true, credits: data.credits !== undefined ? data.credits : 0 });
    } catch (e) {
        return res.json({ success: false, error: handleApiError(e) });
    }
});

app.post('/api/set-session-token', (req, res) => {
    // Session token
    return res.json({ success: true });
});

function respondApiError(res, e, acc) {
    if (e?.code === 900) return res.status(403).json({ success: false, code: 900, errorCode: 900, error: e.message, retryable: false });
    const errorMsg = handleApiError(e);
    const isRetryable = Boolean(e && e.retryable) ||
        errorMsg.includes('FLOW_BUSY_RETRY_LATER') ||
        errorMsg.includes('FLOW_RPC_E_4') ||
        errorMsg.includes('FLOW_RPC_E_5');
    const isAuth = require('./flowError').kind(e) === 'authentication';

    if (isAuth && acc) {
        try {
            const accs = getAccounts();
            if (accs[acc] && accs[acc].status !== 'expired') {
                accs[acc].status = 'expired';
                saveAccounts(accs);
                logDebug(`🔒 Đã tự động đánh dấu tài khoản [${acc}] sang trạng thái 'expired' do lỗi 401`);
            }
        } catch (_) {}
        return res.json({ success: false, error: errorMsg, errorCode: e.code, googleResponse: require('./googleErrorDetails').details(e), isAuthError: true, expiredAccount: acc });
    }
    return res.json({ success: false, error: errorMsg, errorCode: e.code, googleResponse: require('./googleErrorDetails').details(e), retryable: isRetryable });
}

// ==========================================
// 5. GENERATION ENDPOINTS
// ==========================================
const GENERATION_JOBS = new Map();
const GENERATION_JOB_ENDPOINTS = new Set([
    '/generate-video', '/generate-image-pro'
]);

// Media IDs on Flow belong to one account, so input images are attached only once the
// queue has chosen the account: reference files are uploaded for that account (cached per
// account + content), and pre-uploaded images are picked from imagesByAccount.
const REFERENCE_IMAGE = /\.(png|jpe?g|webp)$/i;
// hooks.upload(file, error?) reports each reference upload (project request records).
async function resolveAccountImages(endpoint, d, acc, hooks = {}) {
    let ids = null;
    if (Array.isArray(d.referencePaths) && d.referencePaths.length) {
        ids = [];
        for (const file of d.referencePaths) {
            if (typeof file !== 'string' || !path.isAbsolute(file) || !REFERENCE_IMAGE.test(file)) throw Object.assign(new Error('Đường dẫn ảnh tham chiếu không hợp lệ'), { permanent: true });
            let b64;
            try { b64 = imageFileToBase64(file); } catch (_) { b64 = null; }
            require('./jobProgress').report('upload', { done: ids.length, total: d.referencePaths.length });
            if (!b64) { const e = Object.assign(new Error(`REFERENCE_FILE_MISSING: Không đọc được ảnh tham chiếu ${file}`), { code: 'REFERENCE_FILE_MISSING', permanent: true }); hooks.upload?.(file, e); throw e; }
            try { ids.push(await retryRequest(uploadImageBananaProLogic, b64, acc)); hooks.upload?.(file, null); }
            catch (error) { hooks.upload?.(file, error); throw error; }
        }
    } else if (d.imagesByAccount && typeof d.imagesByAccount === 'object') {
        ids = d.imagesByAccount[acc];
        if (!Array.isArray(ids) || !ids.length) throw Object.assign(new Error(`Chưa upload ảnh cho tài khoản ${acc}`), { permanent: true });
    }
    if (!ids) return d;
    const out = { ...d };
    delete out.referencePaths; delete out.imagesByAccount;
    if (endpoint === '/generate-image-pro') out.referenceImageIds = ids;
    else { out.image = ids[0]; out.image_b64s = ids.slice(1); }
    return out;
}

async function runGenerationJob(endpoint, d, acc) {
    const kind = endpoint === '/generate-image-pro' ? 'image' : 'video';
    // Project jobs save into the project folder (never overwriting) whatever the save mode is.
    const projectJob = require('./projectJobs').prepare(endpoint, d, acc);
    if (projectJob) d = projectJob.data;
    let finished;
    try {
        // Live steps (upload, submit, render polling) for the project screen.
        finished = await require('./jobProgress').run(projectJob?.progress, async () => {
            d = await resolveAccountImages(endpoint, d, acc, projectJob?.hooks || {});
            projectJob?.hooks?.stage?.('generate');
            // Return the model's original file directly; no upscale or resize stage.
            return executeGenerationJob(endpoint, d, acc);
        });
    } catch (error) {
        if (projectJob && projectJob.fail) projectJob.fail(error, acc);
        throw error;
    }
    if (projectJob) return projectJob.finish(finished, acc);
    const settings = getSettings();
    const saveMode = d.saveMode || settings.download_mode || 'manual';
    const saveDirectory = settings.save_path || DEFAULT_DOWNLOAD_DIR;
    if (saveMode === 'auto') await require('./mediaSaver').autoSave(finished, { account: acc, type: kind, directory: saveDirectory, id: uuidv4().slice(0, 8), segment: d.segment });
    return finished;
}

async function executeGenerationJob(endpoint, d, acc) {
    require('./creditPolicy').assertAllowed(acc, endpoint, d);
    if (endpoint === '/generate-video' && !d.previousMediaId) require('./public/videoDurations').plan(d.videoModel || 'veo_3_lite', d.videoDuration, !!(d.video || d.video_path || d.videoMediaId), { relaxed: d.relaxed, hasImages: !!(d.image || d.image_path || d.image_paths?.length || d.image_b64s?.length), hasEndImage: !!(d.end_image || d.end_image_path), isStartEnd: Boolean(d.isStartEnd || d.mode === 'start-end' || d.end_image || d.end_image_path) });
    const tok = getToken(acc);
    if (endpoint === '/generate-video') {
        return retryRequest(
            generateVideoLogic, d.prompt, d.aspectRatio, tok, acc,
            d.image, d.image_path, d.end_image, d.end_image_path,
            d.count || 1, false, null, [...(d.image_paths || []), ...(d.image_b64s || [])], d.relaxed || false,
            d.videoModel || 'veo_3_lite', d.videoDuration ?? 8,
            d.video || null, d.video_path || null, d.video_name || null, d.videoMediaId || null,
            Boolean(d.isStartEnd || d.mode === 'start-end' || d.end_image || d.end_image_path)
        );
    }
    if (endpoint === '/generate-image-pro') {
        return retryRequest(generateProImageLogic, d.prompt, d.aspectRatio, acc || tok, d.count || 1, d.referenceImageIds || [], d.imageModel || 'banana-2.1', d.thinkingLevel);
    }
    throw new Error('Endpoint tạo media không được hỗ trợ');
}

function generationJobError(e, acc) {
    if (e?.code === 900) return { success: false, code: 900, errorCode: 900, error: e.message, retryable: false };
    const error = handleApiError(e);
    const isAuthError = require('./flowError').kind(e) === 'authentication';
    const retryable = Boolean(e && e.retryable) || /FLOW_BUSY_RETRY_LATER|FLOW_RPC_E_[45]/.test(error);
    if (isAuthError && acc) {
        try {
            const accs = getAccounts();
            if (accs[acc]) {
                accs[acc].status = 'expired';
                saveAccounts(accs);
            }
        } catch (_) {}
    }
    return { success: false, error, rawError: require('./adminDebug').redact(e?.message || String(e)), errorCode: e && e.code, googleResponse: require('./googleErrorDetails').details(e), isAuthError, expiredAccount: isAuthError ? acc : undefined, retryable, account: acc || undefined, explanation: require('./contentErrors').explain(e) };
}

// Runs one scene on whichever account of `accounts` is free. If that account fails for an
// account-level reason (login, quota, credit) and the run has other accounts, the account is
// benched and the same scene is queued again for the rest. Content errors are returned as-is.
async function runOnAccounts(kind, endpoint, data, accounts, job, options) {
    const pool = require('./accountPool'), control = require('./flowControl');
    const failovers = [];
    for (;;) {
        control.assertRunning();
        // A run with one account always uses it (no silent bench from an earlier run).
        const usable = accounts.length === 1 ? accounts : pool.available(accounts);
        if (!usable.length) {
            const reasons = accounts.map(a => { const b = pool.list().find(e => e.account === a); return `${a}: ${b ? b.label : 'không dùng được'}`; }).join('; ');
            throw Object.assign(new Error(`ALL_ACCOUNTS_UNAVAILABLE: Không còn tài khoản dùng được (${reasons})`), { code: 'ALL_ACCOUNTS_UNAVAILABLE', permanent: true, failovers });
        }
        let used = null;
        try {
            const result = await generationQueue.run(kind, account => { used = account; return runGenerationJob(endpoint, data, account); }, account => { job.status = 'running'; job.account = account; }, { ...options, accounts: usable });
            return { ...result, account: used || usable[0], failovers };
        } catch (e) {
            const account = used || (usable.length === 1 ? usable[0] : null), issue = pool.issue(e);
            if (account && issue && accounts.length > 1 && e.message !== 'STOPPED_BY_USER') {
                const entry = pool.bench(account, issue, e);
                failovers.push({ account, reason: issue, label: entry.label, error: entry.error });
                logDebug(`🔁 [ACCOUNT POOL] Loại [${account}] khỏi lượt chạy: ${entry.label}. Chuyển cảnh sang tài khoản còn lại.`);
                continue;
            }
            e.account = account; e.failovers = failovers;
            throw e;
        }
    }
}

// Request khởi tạo trả về ngay để Chromium không giữ 6 connection suốt 20-60 giây.
// Công việc thật chạy đồng thời trong Node; client chỉ polling các response rất ngắn.
app.post('/api/generation-jobs', (req, res) => {
    const endpoint = String(req.body?.endpoint || '');
    const data = req.body?.data || {};
    const accounts = Array.isArray(req.body?.accounts) && req.body.accounts.length ? [...new Set(req.body.accounts.map(String))] : req.body?.acc ? [String(req.body.acc)] : [];
    const acc = accounts.length === 1 ? accounts[0] : '';
    if (!GENERATION_JOB_ENDPOINTS.has(endpoint)) return res.status(400).json({ success: false, error: 'Endpoint không hợp lệ' });
    const jobId = uuidv4();
    req.ipAdmission?.hold();
    const control = require('./flowControl');
    const jobEpoch = control.getEpoch();
    const job = { status: 'queued', createdAt: Date.now(), receivedAtMs: req.receivedAtMs, endpoint, acc, accounts };
    GENERATION_JOBS.set(jobId, job);
    (async () => {
        try {
            control.assertRunning();
            if (jobEpoch !== control.getEpoch()) throw new Error('STOPPED_BY_USER');
            const kind = /image/.test(endpoint) ? 'image' : 'video';
            const result = accounts.length
                ? await runOnAccounts(kind, endpoint, data, accounts, job, { jobId, receivedAtMs: req.receivedAtMs })
                : await generationQueue.run(kind, () => runGenerationJob(endpoint, data, acc), () => { job.status = 'running'; }, { jobId, receivedAtMs: req.receivedAtMs });
            if (jobEpoch === control.getEpoch()) GENERATION_JOBS.set(jobId, { status: 'done', createdAt: Date.now(), result });
        } catch (e) {
            if (jobEpoch === control.getEpoch()) GENERATION_JOBS.set(jobId, { status: 'done', createdAt: Date.now(), result: { ...generationJobError(e, e.account || job.account || acc), failovers: e.failovers || [] } });
        } finally { req.ipAdmission?.release(); }
    })();
    return res.status(202).json({ success: true, jobId, receivedAtMs: req.receivedAtMs, status: 'queued' });
});

function generationJobView(job, queue) {
    if (job.status !== 'done') return { success: true, status: job.status, receivedAtMs: job.receivedAtMs, account: job.account || job.acc || null, createdAt: job.createdAt, ...(job.results ? { completed: job.completed, currentAccount: job.currentAccount, accounts: job.accounts, results: job.results } : {}), ...(queue ? { queue } : {}) };
    return { success: true, status: 'done', result: job.result };
}
app.get('/api/generation-jobs/:jobId', (req, res) => {
    const job = GENERATION_JOBS.get(req.params.jobId);
    if (!job) return res.status(404).json({ success: false, error: 'Job không tồn tại hoặc đã hết hạn' });
    return res.json(generationJobView(job, job.status !== 'done' ? generationQueue.snapshot() : null));
});
// One request for the status of many jobs (the UI used to ask one by one, 6 at a time).
// Unknown IDs come back as { missing: true } (backend restarted or job expired).
app.post('/api/generation-jobs/status', (req, res) => {
    const ids = Array.isArray(req.body?.ids) ? req.body.ids.slice(0, 5000).map(String) : [];
    const jobs = {};
    for (const id of ids) { const job = GENERATION_JOBS.get(id); jobs[id] = job ? generationJobView(job, null) : { missing: true }; }
    return res.set('Cache-Control', 'no-store').json({ success: true, jobs });
});

setInterval(() => {
    const cutoff = Date.now() - 30 * 60 * 1000;
    for (const [id, job] of GENERATION_JOBS) {
        if (job.status === 'done' && job.createdAt < cutoff) GENERATION_JOBS.delete(id);
    }
}, 5 * 60 * 1000).unref();

// All legacy synchronous media routes share the same scheduler as background jobs.
app.post([...GENERATION_JOB_ENDPOINTS], async (req, res) => {
    const acc = req.query.acc;
    try {
        const result = await generationQueue.run(/image/.test(req.path) ? 'image' : 'video', () => runGenerationJob(req.path, req.body || {}, acc), () => {}, { accounts: acc ? [acc] : undefined, receivedAtMs: req.receivedAtMs });
        return res.json(result);
    } catch (e) { return respondApiError(res, e, acc); }
});

app.post('/api/upload-image-pro', async (req, res) => {
    const acc = req.query.acc;
    const d = req.body || {};
    const tok = getToken(acc);

    let imgData = d.rawImageBytes || d.image;
    const imagePath = d.image_path;
    if (imagePath && !imgData) {
        try {
            imgData = imageFileToBase64(imagePath);
        } catch (e) {
            return res.json({ success: false, error: 'Lỗi đọc file' });
        }
    }

    try {
        const mediaId = await retryRequest(uploadImageBananaProLogic, imgData, acc || tok);
        return res.json({ success: true, imageId: mediaId });
    } catch (e) {
        return res.json({ success: false, error: handleApiError(e) });
    }
});

// ==========================================
// 6. SYSTEM CONTROLS & SETTINGS
// ==========================================
app.post('/api/stop', (req, res) => {
    stopAllLogic();
    generationQueue.cancel();
    GENERATION_JOBS.clear();
    return res.json({ success: true });
});
app.post('/api/logs/clear', async (req, res) => {
    require('./utils').clearRecentLogs();
    await fs.promises.writeFile(path.join(WRITE_DIR, 'debug_log.txt'), '', 'utf8');
    res.json({ success: true });
});

app.post('/api/reset-stop', (req, res) => {
    resetStopLogic();
    generationQueue.resume();
    return res.json({ success: true });
});
// Pause: running jobs finish, queued jobs stay queued until resume.
app.post('/api/pause', (req, res) => res.json({ success: true, ...generationQueue.pause() }));
app.post('/api/resume', (req, res) => res.json({ success: true, ...generationQueue.resume() }));

app.get('/api/get-settings', (req, res) => {
    return res.json(getSettings());
});

app.get('/api/generation-limits', (req, res) => res.json({ success: true, ...generationQueue.snapshot() }));
app.get('/api/app-concurrency', (req, res) => res.json({ success: true, threads: require('./appConcurrency').configuredThreads(generationQueue.limits) }));
app.get('/api/captcha-browsers', (req, res) => res.json({ success: true, count: require('./appConcurrency').browserCount(), active: getSeleniumFetcher()?.snapshot?.().target || 0 }));
app.post('/api/captcha-browsers', async (req, res) => {
    try {
        const count = Number(req.body?.count);
        if (!Number.isInteger(count) || count < 0 || count > 10) {
            return res.status(400).json({ success: false, error: 'Số Chrome phải từ 0 đến 10 (0 = tự động)' });
        }
        const cfg = require('./appConcurrency');
        cfg.save(cfg.configuredThreads(generationQueue.limits), count);
        
        // Áp dụng NGAY LẬP TỨC cho browser pool của API mà không cần khởi động lại!
        const pool = getSeleniumFetcher();
        if (pool) {
            if (typeof pool.setTarget === 'function') {
                await pool.setTarget(count > 0 ? count : 1);
            } else if (typeof pool.ensureCapacity === 'function') {
                pool.target = count > 0 ? count : 1;
                await pool.ensureCapacity(true);
            }
        }
        return res.json({ success: true, count: cfg.browserCount(), active: pool?.target || count });
    } catch (e) { return res.status(400).json({ success: false, error: e.message }); }
});
app.post('/api/profiles/credit-lock', (req, res) => {
    const { account, locked } = req.body || {}, profiles = getAccounts();
    if (!profiles[account] || profiles[account].type !== 'ultra' || typeof locked !== 'boolean') return res.status(400).json({ success: false, error: 'Chọn tài khoản Ultra và locked=true/false' });
    profiles[account].creditLocked = locked; saveAccounts(profiles, true);
    return res.json({ success: true, account, creditLocked: locked });
});
app.post('/api/app-concurrency', (req, res) => {
    try {
        const threads = req.body?.threads;
        require('./studioLimits').save(generationQueue, { image: threads, video: Math.min(threads, 20) });
        return res.json({ success: true, ...require('./appConcurrency').save(threads) });
    }
    catch (e) { return res.status(400).json({ success: false, error: e.message }); }
});
app.post('/api/generation-limits', (req, res) => {
    try { return res.json({ success: true, ...require('./studioLimits').save(generationQueue, req.body) }); }
    catch (e) { return res.status(400).json({ success: false, error: e.message }); }
});
app.get('/api/studio/concurrency', (req, res) => res.json({ success: true, ...generationQueue.snapshot(), maximum: require('./studioLimits').MAX }));
app.post('/api/studio/concurrency', (req, res) => {
    try {
        const result = require('./studioLimits').save(generationQueue, req.body, Object.values(getAccounts()).filter(p => ['pro', 'ultra'].includes(p.type)).length);
        require('./appConcurrency').save(Math.max(result.limits.image, result.limits.video));
        return res.json({ success: true, ...result, maximum: require('./studioLimits').MAX });
    } catch (error) { return res.status(400).json({ success: false, error: error.message }); }
});
app.post('/api/save-settings', (req, res) => {
    try {
        const cur = getSettings();
        const updated = { ...cur, ...(req.body || {}) };
        saveSettings(updated);
        return res.json({ success: true, settings: updated });
    } catch (e) {
        return res.status(500).json({ success: false, error: e.message });
    }
});

// ==========================================
// 7. FILE DIALOGS & ELECTRON NATIVE BRIDGE
// ==========================================
app.post('/api/choose-folder', async (req, res) => {
    if (electronDialogHandler) {
        try {
            const selectedPath = await electronDialogHandler({ title: 'Chọn thư mục lưu ảnh và video', defaultPath: getSettings().save_path || DEFAULT_DOWNLOAD_DIR, properties: ['openDirectory', 'createDirectory'] });
            if (selectedPath) {
                const settings = getSettings();
                settings.save_path = selectedPath;
                saveSettings(settings);
                return res.json({ success: true, path: selectedPath });
            }
            return res.json({ success: false, canceled: true });
        } catch (e) {
            return res.json({ success: false, error: e.message });
        }
    }
    return res.json({ success: false, error: 'Hãy mở CHAY_APP.bat để chọn thư mục bằng hộp thoại Windows.' });
});

app.get('/api/browser/status', (req, res) => {
    const fetcher = getSeleniumFetcher();
    res.json({ success: true, ready: Boolean(fetcher?.isReady), error: fetcher?.lastError || null });
});
app.post('/api/browser/start', async (req, res) => {
    try { await require('./browserService').ensureBrowser(); res.json({ success: true, ready: true }); }
    catch (e) { res.status(500).json({ success: false, error: e.message }); }
});
app.post('/api/browser/restart', async (req, res) => {
    try {
        const fetcher = getSeleniumFetcher();
        if (fetcher) {
            fetcher.clearAndReload('manual_restart').catch(err => {
                console.error('[API] Lỗi khi xóa data & mở tab mới:', err.message);
            });
        } else {
            require('./browserService').ensureBrowser().catch(() => {});
        }
        res.json({ success: true, message: 'Đang xóa sạch full dữ liệu duyệt web, đóng tab cũ và mở tab mới' });
    } catch (e) {
        res.status(500).json({ success: false, error: e.message });
    }
});
app.post('/api/browser/clear-data', async (req, res) => {
    try {
        const fetcher = getSeleniumFetcher();
        if (fetcher) {
            fetcher.clearAndReload('manual_clear_data').catch(err => {
                console.error('[API] Lỗi clear-data:', err.message);
            });
        } else {
            require('./browserService').ensureBrowser().catch(() => {});
        }
        res.json({ success: true, message: 'Đang xóa sạch full dữ liệu duyệt web, đóng tab cũ và mở tab mới' });
    } catch (e) {
        res.status(500).json({ success: false, error: e.message });
    }
});

// --- API QUẢN LÝ PROXY CHO SELENIUM CAPTCHA ---
app.get('/api/proxies', (req, res) => {
    const proxyManager = require('./proxyManager');
    const fetcher = getSeleniumFetcher();
    const poolSnapshot = fetcher?.snapshot ? fetcher.snapshot() : null;
    const activeWorkers = poolSnapshot?.workers || [];
    res.json({
        success: true,
        raw: proxyManager.getRawProxiesText(),
        proxies: proxyManager.getProxies(),
        workers: proxyManager.getWorkerStatusList(activeWorkers),
        status: {
            ...proxyManager.getStatus(),
            seleniumReady: Boolean(fetcher?.isReady),
            seleniumStatus: fetcher?.isReady ? 'ready' : (fetcher ? 'init' : 'idle'),
            seleniumError: fetcher?.lastError || null,
            pool: poolSnapshot
        },
        logs: proxyManager.getLogs()
    });
});

app.post('/api/proxies', async (req, res) => {
    try {
        const { text, autoRotateOnError, useProxyForRequests } = req.body || {};
        const proxyManager = require('./proxyManager');
        const result = proxyManager.saveProxies(
            text || '', 
            autoRotateOnError !== undefined ? autoRotateOnError : true,
            typeof useProxyForRequests === 'boolean' ? useProxyForRequests : undefined
        );
        await proxyManager.ensureProviders();
        const fetcher = getSeleniumFetcher();

        // Cập nhật Realtime ngay lập tức cho các Chrome đang chạy mà không cần tắt đi bật lại!
        if (fetcher && typeof fetcher.updateProxiesRealtime === 'function') {
            await fetcher.updateProxiesRealtime({ refresh: true });
        } else if (fetcher && typeof fetcher.setProxy === 'function') {
            await fetcher.setProxy(proxyManager.getCurrentProxy(), { refresh: true });
        }

        if (fetcher && proxyManager.getProxies().some(p => p.provider)) {
            await require('./browserService').restartAllBrowsers();
            proxyManager.invalidatePublicIp();
        }
        const activeFetcher = getSeleniumFetcher();
        const poolSnapshot = activeFetcher?.snapshot?.() || null;
        res.json({
            success: true,
            count: result.count,
            proxies: proxyManager.getProxies(),
            workers: proxyManager.getWorkerStatusList(poolSnapshot?.workers || []),
            status: {
                ...proxyManager.getStatus(),
                seleniumReady: Boolean(activeFetcher?.isReady),
                seleniumStatus: activeFetcher?.isReady ? 'ready' : (activeFetcher ? 'init' : 'idle'),
                seleniumError: activeFetcher?.lastError || null,
                pool: poolSnapshot
            },
            logs: proxyManager.getLogs()
        });
    } catch (e) {
        res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/proxies/toggle-requests', (req, res) => {
    try {
        const { useProxyForRequests } = req.body || {};
        const proxyManager = require('./proxyManager');
        const enabled = proxyManager.setProxyForRequests(useProxyForRequests);
        res.json({
            success: true,
            useProxyForRequests: enabled,
            status: proxyManager.getStatus()
        });
    } catch (e) {
        res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/proxies/worker-set', async (req, res) => {
    try {
        const { workerIndex, proxyIndex } = req.body || {};
        const proxyManager = require('./proxyManager');
        const p = proxyManager.setWorkerProxyIndex(Number(workerIndex) || 0, Number(proxyIndex) || 0);
        const fetcher = getSeleniumFetcher();
        let reloaded = false;

        // Cập nhật Realtime cho Chrome worker này mà không cần tắt đi bật lại
        if (fetcher && typeof fetcher.setWorkerProxy === 'function') {
            await fetcher.setWorkerProxy(Number(workerIndex) || 0, p, { refresh: true });
            reloaded = true;
        } else if (fetcher && Array.isArray(fetcher.workers) && fetcher.workers[workerIndex]) {
            const w = fetcher.workers[workerIndex];
            if (w.fetcher && typeof w.fetcher.setProxy === 'function') {
                await w.fetcher.setProxy(p, { refresh: true });
                reloaded = true;
            }
        }

        res.json({
            success: true,
            proxy: p ? p.chromeFlag : 'Trực tiếp (Không Proxy)',
            reloaded,
            status: proxyManager.getStatus()
        });
    } catch (e) {
        res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/proxies/rotate', async (req, res) => {
    try {
        return res.json(await require('./proxyRotation').rotateManual(req.body || {}));
    } catch (error) {
        if (error.retryAfterSeconds) res.set('Retry-After', String(error.retryAfterSeconds));
        return res.status(error.httpStatus || 502).json({ success: false, error: error.message, code: error.code,
            ...(error.providerStatusCode ? { providerStatusCode: error.providerStatusCode } : {}),
            ...(error.retryAfterSeconds ? { retryAfterSeconds: error.retryAfterSeconds, retryAt: error.retryAt } : {}) });
    }
});

app.post('/api/proxies/test', async (req, res) => {
    try {
        const { proxy } = req.body || {};
        const proxyManager = require('./proxyManager');
        const testRes = await proxyManager.testProxyConnection(proxy || null);
        res.json(testRes);
    } catch (e) {
        res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/proxies/test-all', async (req, res) => {
    try {
        const proxyManager = require('./proxyManager');
        const result = await proxyManager.testAllProxies();
        res.json(result);
    } catch (e) {
        res.status(500).json({ success: false, error: e.message });
    }
});

app.post('/api/open-folder', (req, res) => {
    try {
        const settings = getSettings();
        const folder = (req.body && req.body.folder) || settings.save_path || path.join(WRITE_DIR, 'downloads');
        if (!fs.existsSync(folder)) {
            fs.mkdirSync(folder, { recursive: true });
        }
        const { exec } = require('child_process');
        exec(`explorer "${folder}"`);
        return res.json({ success: true, path: folder });
    } catch (e) {
        return res.json({ success: false, error: e.message });
    }
});

app.get('/api/open-file-dialog', async (req, res) => {
    const allowMultiple = req.query.multiple === 'true';
    if (electronDialogHandler) {
        try {
            const properties = ['openFile'];
            if (allowMultiple) properties.push('multiSelections');
            const result = await electronDialogHandler({ properties });
            if (result) {
                if (allowMultiple) return res.json({ success: true, paths: Array.isArray(result) ? result : [result] });
                return res.json({ success: true, path: Array.isArray(result) ? result[0] : result });
            }
            return res.json({ success: false });
        } catch (e) {
            return res.json({ success: false, error: e.message });
        }
    }
    return res.json({ success: false, error: 'Electron dialog handler not ready' });
});

app.post('/api/save-file', async (req, res) => {
    try { return res.json(await require('./mediaSaver').save(req.body || {})); }
    catch (error) { return res.json({ success: false, error: require('./adminDebug').redact(error.message) }); }
});

app.get('/video-proxy', async (req, res) => {
    const { url, a: acc } = req.query;
    if (!url || !acc) return res.status(400).send("Missing parameters");
    let parsedUrl;
    try { parsedUrl = new URL(url); } catch (_) { return res.status(400).send('Invalid video URL'); }
    if (url.includes('storage.googleapis.com') || url.includes('flow-content.google') || url.includes('Signature=')) {
        try {
            const resp = await axios.get(url, { headers: COMMON_HEADERS, responseType: 'stream', timeout: 60000 });
            res.status(resp.status);
            Object.entries(resp.headers).forEach(([k, v]) => {
                if (!['content-encoding', 'content-length', 'transfer-encoding', 'connection'].includes(k.toLowerCase())) {
                    res.setHeader(k, v);
                }
            });
            return resp.data.pipe(res);
        } catch (e) {
            logDebug(`Video proxy direct error: ${e.message}`);
            return res.status(500).send(e.message);
        }
    }

    const tok = getToken(acc);
    const cookie = getCookie(acc);
    const isLabsUrl = url.includes('labs.google');

    const authAttempts = [];
    if (isLabsUrl && cookie) {
        authAttempts.push({ method: 'cookie', headers: { ...COMMON_HEADERS, 'Cookie': cookie, 'X-TRPC-Source': 'web' } });
    }
    if (tok) {
        if (tok.includes(';') && tok.includes('=')) {
            authAttempts.push({ method: 'token_as_cookie', headers: { ...COMMON_HEADERS, 'Cookie': tok } });
        } else {
            authAttempts.push({ method: 'bearer', headers: { ...COMMON_HEADERS, 'Authorization': `Bearer ${tok}` } });
        }
    }

    for (const attempt of authAttempts) {
        try {
            const resp = await axios.get(url, { headers: attempt.headers, responseType: 'stream', timeout: 30000 });
            if (resp.status === 200) {
                Object.entries(resp.headers).forEach(([k, v]) => {
                    if (!['content-encoding', 'content-length', 'transfer-encoding', 'connection'].includes(k.toLowerCase())) {
                        res.setHeader(k, v);
                    }
                });
                return resp.data.pipe(res);
            }
        } catch (e) {
            logDebug(`Video proxy attempt failed: ${e.message}`);
        }
    }

    return res.status(500).send("Failed to stream video proxy");
});

app.get('/video-file', (req, res) => {
    const filePath = req.query.path;
    if (!filePath || !fs.existsSync(filePath)) return res.status(404).send("File not found");
    res.sendFile(filePath);
});

// ==========================================
// 10. CAPTCHA ENDPOINTS
// ==========================================
app.get('/get-token', async (req, res) => {
    const action = req.query.action || 'IMAGE_GENERATION';
    try {
        const token = await getCaptchaTokenFromService(action);
        return res.json({ token });
    } catch (e) {
        return res.status(500).json({ error: e.message });
    }
});

app.post('/reset', async (req, res) => {
    await resetCaptchaService();
    return res.json({ success: true });
});

// ==========================================
// 11. HEALTH & METRICS ENDPOINTS (FOR PM2 & MONITORING)
// ==========================================
app.get('/api/health', (req, res) => {
    return res.json({
        status: 'ok',
        uptime: Math.round(process.uptime()),
        memory: {
            heapUsedMB: Math.round(process.memoryUsage().heapUsed / 1024 / 1024),
            heapTotalMB: Math.round(process.memoryUsage().heapTotal / 1024 / 1024),
            rssMB: Math.round(process.memoryUsage().rss / 1024 / 1024)
        },
        metrics: METRICS
    });
});

app.get('/api/debug-logs', (req, res) => {
    const limit = Math.min(parseInt(req.query.limit, 10) || 100, 500);
    return res.json({
        metrics: METRICS,
        logs: getRecentLogs(limit)
    });
});


module.exports = { app, setElectronHandlers };

// ==========================================
// 12. STANDALONE & PM2 RUNNER
// ==========================================
if (require.main === module) {
    const http = require('http');
    const PORT = parseInt(process.env.PORT, 10) || 3366;

    const server = http.createServer(app);
    server.timeout = 0;
    server.keepAliveTimeout = 0;
    server.headersTimeout = 0;
    server.requestTimeout = 0;

    let seleniumFetcher = null;

    server.listen(PORT, process.env.HOST || '127.0.0.1', async () => {
        const mem = Math.round(process.memoryUsage().heapTotal / 1024 / 1024);
        console.log(`================================================================`);
        console.log(`🚀 [AUTOVIRALX BACKEND] Đang chạy độc lập / PM2 trên port ${PORT}`);
        console.log(`🔥 Max Heap Memory: ~${mem} MB | Node ${process.version}`);
        console.log(`⚡ API Health: http://127.0.0.1:${PORT}/api/health`);
        console.log(`📊 UI Dashboard: http://127.0.0.1:${PORT}`);
        let currentKey = '';
        try { currentKey = require('./apiAuth').readKey(); } catch (_) {}
        const debugUrl = `http://127.0.0.1:${PORT}/`;
        console.log(`🔎 Admin Debug: ${debugUrl}`);
        console.log(`📝 Debug Log: debug_log.txt`);
        console.log(`================================================================`);
        logDebug(`[SERVER] Khởi động chế độ Standalone / PM2 trên port ${PORT}`);

        // Only launch a browser when the launcher explicitly requests it.
        if (process.env.AUTO_OPEN === '1') {
            const { exec } = require('child_process');
            const targetUrl = process.env.FLOW_API_MODE === '1' ? debugUrl : `http://127.0.0.1:${PORT}/`;
            const openCmd = process.platform === 'win32' ? `start "" "${targetUrl}"` : `open "${targetUrl}"`;
            setTimeout(() => {
                exec(openCmd, () => {});
            }, 800);
        }

        try {
            console.log('🤖 [Selenium] Mở Chrome lấy captcha cho API...');
            seleniumFetcher = await require('./browserService').ensureBrowser();
        } catch (e) {
            console.warn('⚠️ Selenium init warning:', e.message);
        }
    });

    const shutdown = async (signal) => {
        console.log(`🛑 [SERVER] Nhận tín hiệu ${signal}. Đang đóng...`);
        stopAllLogic();
        GENERATION_JOBS.clear();
        if (seleniumFetcher) {
            try { await seleniumFetcher.close(); } catch (_) {}
        }
        server.close(() => {
            console.log('✅ Server đã dừng hoàn toàn.');
            process.exit(0);
        });
    };

    process.on('SIGINT', () => shutdown('SIGINT'));
    process.on('SIGTERM', () => shutdown('SIGTERM'));
}
