// camoufoxTokenFetcher.js - Trình duyệt Anti-Detect Camoufox (Playwright + Firefox)
// Mỗi worker chạy một profile Fingerprint C++ hoàn toàn độc lập (OS, Screen, WebGL, Canvas, Fonts, Hardware)
require('./zstdPolyfill');

let CamoufoxFn = null;
let NewContextFn = null;
async function loadCamoufox() {
    if (!CamoufoxFn) {
        const mod = await import('camoufox');
        CamoufoxFn = mod.Camoufox || mod.default?.Camoufox || mod.default;
        NewContextFn = mod.NewContext || mod.AsyncNewContext || mod.default?.NewContext;
    }
    return { Camoufox: CamoufoxFn, NewContext: NewContextFn };
}

const proxyManager = require('./proxyManager');

const GOOGLE_FLOW_URL = "https://flow.google.com/";
const SITE_KEY = "6LdsFiUsAAAAAIjVDZcuLhaHiDn5nnHVXVRQGeMV";
const MAX_CONSECUTIVE_ERRORS = 5;

// Bộ sinh cấu hình vân tay (Fingerprint) sạch 100% ngẫu nhiên
function generateCleanFingerprint(workerIndex, resetCount = 0) {
    const OS_OPTIONS = [
        { os: 'windows', namePrefix: 'Windows 11 Pro' },
        { os: 'macos', namePrefix: 'macOS Apple Silicon' },
        { os: 'windows', namePrefix: 'Windows 10 Workstation' },
        { os: 'linux', namePrefix: 'Ubuntu Linux Workstation' }
    ];
    const SCREEN_OPTIONS = [
        { width: 1920, height: 1080, label: '1080p FHD' },
        { width: 2560, height: 1440, label: '1440p 2K QHD' },
        { width: 1536, height: 864, label: '864p HD+' },
        { width: 1440, height: 900, label: '900p Retina' },
        { width: 1920, height: 1200, label: '1200p WUXGA' },
        { width: 1680, height: 1050, label: '1050p WSXGA' },
        { width: 1366, height: 768, label: '768p Laptop' }
    ];
    const CORE_OPTIONS = [6, 8, 12, 16, 24];
    const RAM_OPTIONS = [8, 16, 32, 64];

    // Xáo trộn ngẫu nhiên dựa trên workerIndex + resetCount + Math.random để không bao giờ trùng
    const rand = Math.floor(Math.random() * 1000);
    const osIdx = (workerIndex + resetCount + rand) % OS_OPTIONS.length;
    const screenIdx = (workerIndex * 2 + resetCount * 3 + rand) % SCREEN_OPTIONS.length;
    const coreIdx = (workerIndex + resetCount * 2 + rand) % CORE_OPTIONS.length;
    const ramIdx = (workerIndex + resetCount + rand) % RAM_OPTIONS.length;

    const osObj = OS_OPTIONS[osIdx];
    const screen = SCREEN_OPTIONS[screenIdx];
    const cores = CORE_OPTIONS[coreIdx];
    const ram = RAM_OPTIONS[ramIdx];

    return {
        os: osObj.os,
        screen: { width: screen.width, height: screen.height },
        hardwareConcurrency: cores,
        deviceMemory: ram,
        name: `${osObj.namePrefix} [${screen.label}, ${cores} Cores, ${ram}GB RAM] (v${resetCount + 1})`
    };
}

class CamoufoxTokenFetcher {
    constructor(options = {}) {
        if (typeof options === 'number') options = { workerIndex: options };
        this.workerIndex = options.workerIndex || 0;
        this.assignedProxy = options.proxy || null;
        this.browser = null;
        this.context = null;
        this.page = null;
        this.isReady = false;
        this.consecutiveErrors = 0;
        this.statusCallback = null;
        this._queue = [];
        this._pumping = false;
        this._resetting = false;
        this.lastError = null;
        this.currentProxy = null;
        this._resetPromise = null;
        this.sessionVersion = 0;
        this.poolManaged = false;
        this.fingerprintProfile = null;
        this.resetCount = 0;
    }

    // Driver shim tương thích với CaptchaBrowserPool (vẫn dùng getWindowHandle / driver check)
    get driver() {
        if (!this.page || this.page.isClosed()) return null;
        return {
            getWindowHandle: async () => {
                if (!this.page || this.page.isClosed()) throw new Error('Page closed');
                return 'camoufox_page';
            },
            quit: async () => this.close()
        };
    }

    setStatusCallback(cb) {
        this.statusCallback = cb;
    }

    updateStatus(status, message) {
        if (this.statusCallback) {
            this.statusCallback({ status, message, timestamp: Date.now(), workerIndex: this.workerIndex });
        }
    }

    sleep(ms) {
        return new Promise(resolve => setTimeout(resolve, ms));
    }

    async initBrowser(forceNew = false) {
        try {
            const proxyInfo = this.assignedProxy || proxyManager.getWorkerProxy(this.workerIndex) || proxyManager.getCurrentProxy();
            this.currentProxy = proxyInfo;
            const tag = `[Camoufox #${this.workerIndex + 1}]`;

            // Sinh profile fingerprint sạch 100% ngẫu nhiên
            const preset = generateCleanFingerprint(this.workerIndex, this.resetCount);
            this.fingerprintProfile = preset;

            console.log(`🦊 ${tag} Khởi động Camoufox Anti-Detect Profile Mới: [${preset.name}]...`);
            if (proxyInfo) {
                console.log(`🌐 ${tag} Sử dụng Proxy: ${proxyInfo.chromeFlag}`);
                this.updateStatus('init', `${tag} Mở Camoufox qua Proxy ${proxyInfo.chromeFlag} [${preset.os}]...`);
            } else {
                console.log(`🌐 ${tag} Không dùng proxy (Trực tiếp)`);
                this.updateStatus('init', `${tag} Mở Camoufox trực tiếp [${preset.os}]...`);
            }

            // Cấu hình Camoufox với C++ Native Spoofing & Fingerprinting
            const camoufoxOptions = {
                headless: false,
                os: preset.os,
                screen: preset.screen,
                hardwareConcurrency: preset.hardwareConcurrency,
                deviceMemory: preset.deviceMemory,
                geoip: true, // Tự động căn chỉnh Timezone & Locale theo IP Proxy
                enable_cache: false
            };

            // Gán Proxy native qua Playwright
            if (proxyInfo) {
                camoufoxOptions.proxy = {
                    server: `${proxyInfo.protocol || 'http'}://${proxyInfo.host}:${proxyInfo.port}`,
                    username: proxyInfo.username || undefined,
                    password: proxyInfo.password || undefined
                };
            }

            // Khởi chạy trình duyệt Camoufox mới hoàn toàn
            const { Camoufox, NewContext } = await loadCamoufox();
            this.browser = await Camoufox(camoufoxOptions);
            this.context = await NewContext(this.browser, {
                os: preset.os,
                screen: preset.screen,
                hardwareConcurrency: preset.hardwareConcurrency,
                deviceMemory: preset.deviceMemory,
                proxy: camoufoxOptions.proxy,
                enable_cache: false
            });
            this.page = await this.context.newPage();

            // Set timeout tiêu chuẩn
            this.page.setDefaultTimeout(35000);
            this.page.setDefaultNavigationTimeout(60000);

            // Điều hướng tới Google Flow với cơ chế chờ proxy bắt nhịp và F5 thử lại liên tục 10 lần
            await this.navigateToFlowWithRetry(10, 2500);

            this.isReady = true;
            this.lastError = null;
            console.log(`✅ ${tag} Camoufox Anti-Detect sẵn sàng với Fingerprint: ${preset.name}!`);
            this.updateStatus('ready', proxyInfo ? `Camoufox sẵn sàng [Proxy: ${proxyInfo.chromeFlag}]` : 'Camoufox đã sẵn sàng');
            return true;
        } catch (error) {
            // Nếu F5 10 lần không được và chưa restart: Tắt và mở lại Camoufox một lần
            if (!this._hasRestartedOnce) {
                this._hasRestartedOnce = true;
                console.warn(`⚠️ ${tag} Đã F5 10 lần không được. Tiến hành TẮT VÀ MỞ LẠI Camoufox...`);
                this.updateStatus('restarting', `${tag} F5 10 lần thất bại -> Tắt mở lại Camoufox...`);
                await this.close();
                await this.sleep(2000);
                const ok = await this.initBrowser(true);
                this._hasRestartedOnce = false;
                return ok;
            }

            this._hasRestartedOnce = false;
            const timeoutMsg = `Proxy ETIMEDOUT: Hết thời gian chờ kết nối (Đã F5 10 lần & tắt mở lại Camoufox vẫn không phản hồi)`;
            console.error(`❌ Lỗi khởi tạo Camoufox #${this.workerIndex + 1}: ${timeoutMsg}`);
            this.lastError = timeoutMsg;
            await this.close();
            this.isReady = false;
            this.updateStatus('error', timeoutMsg);
            return false;
        }
    }

    // Điều hướng tới Google Flow kèm cơ chế tự động chờ proxy và F5 thử lại liên tục 10 lần
    async navigateToFlowWithRetry(maxRetries = 10, retryDelayMs = 2500) {
        const tag = `[Camoufox #${this.workerIndex + 1}]`;
        let lastErr = null;

        for (let attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                if (attempt === 1) {
                    console.log(`📱 ${tag} Đang mở Google Flow...`);
                    this.updateStatus('navigating', 'Đang truy cập Google Flow...');
                    await this.page.goto(GOOGLE_FLOW_URL, { waitUntil: 'domcontentloaded', timeout: 35000 });
                } else {
                    console.log(`🔄 ${tag} Proxy chưa kịp bắt nhịp, F5 tải lại Google Flow (Lần ${attempt}/${maxRetries})...`);
                    this.updateStatus('navigating', `Proxy đang kết nối, F5 thử lại (${attempt}/${maxRetries})...`);
                    try {
                        await this.page.reload({ waitUntil: 'domcontentloaded', timeout: 35000 });
                    } catch (_) {
                        await this.page.goto(GOOGLE_FLOW_URL, { waitUntil: 'domcontentloaded', timeout: 35000 });
                    }
                }

                await this.sleep(2500);

                const currentUrl = this.page.url() || '';
                const title = await this.page.title().catch(() => '');
                const isError = !currentUrl || currentUrl.startsWith('about:neterror') || title.toLowerCase().includes('error');

                if (isError) {
                    throw new Error(`Camoufox chưa tải được trang (Proxy ETIMEDOUT / Lỗi mạng, Title: "${title}", URL: ${currentUrl})`);
                }

                console.log(`✅ ${tag} Đã kết nối thành công tới Google Flow!`);
                return true;
            } catch (err) {
                lastErr = err;
                const errShort = (err.message || '').split('\n')[0].substring(0, 150);
                if (attempt < maxRetries) {
                    console.warn(`⚠️ ${tag} Lần ${attempt}/${maxRetries} chưa kết nối được (${errShort}). Chờ ${retryDelayMs / 1000}s rồi F5 tải lại...`);
                    this.updateStatus('waiting_proxy', `Proxy chưa kịp kết nối, chờ ${retryDelayMs / 1000}s F5 lại (${attempt}/${maxRetries})...`);
                    await this.sleep(retryDelayMs);
                } else {
                    console.error(`❌ ${tag} Đã thử F5 ${maxRetries} lần nhưng proxy vẫn chưa vào được Google Flow: ${errShort}`);
                    throw lastErr;
                }
            }
        }
        return false;
    }

    async close() {
        this.isReady = false;
        try {
            if (this.page && !this.page.isClosed()) await this.page.close().catch(() => {});
            if (this.context) await this.context.close().catch(() => {});
            if (this.browser) await this.browser.close().catch(() => {});
        } catch (_) {}
        this.page = null;
        this.context = null;
        this.browser = null;
    }

    // Khi Flow chặn hoặc lỗi liên tiếp: KHÔNG CẦN TẮT TRÌNH DUYỆT - CHỈ CẦN XÓA FULL DATA, TẠO THÔNG SỐ VÂN TAY/SESSION MỚI, ĐÓNG TAB CŨ & MỞ TAB MỚI
    clearAndReload(reason = 'error') {
        if (this._resetPromise) return this._resetPromise;
        this._resetPromise = (async () => {
            this.sessionVersion = (this.sessionVersion || 0) + 1;
            if (!this.poolManaged) require('./captchaGeneration').beginReset();
            this._resetting = true;
            this.isReady = false;
            const tag = `[Camoufox #${this.workerIndex + 1}]`;
            console.log(`\n🧹 ${tag} PHÁT HIỆN LỖI/CHẶN -> RESET XÓA FULL DATA, TẠO VÂN TAY MỚI, ĐÓNG TAB CŨ & MỞ TAB MỚI (Lý do: ${reason})...`);
            this.updateStatus('resetting', `${tag} Đóng tab cũ, xóa full data & đổi vân tay mới...`);

            try {
                // 1. Tự động xoay Proxy tiếp theo: Chỉ xoay khi bị lỗi 5 lần liên tiếp không lấy được captcha
                if (reason === 'consecutive_errors' && proxyManager.hasProxies() && proxyManager.isAutoRotateEnabled()) {
                    const nextProxy = proxyManager.rotateWorkerProxy(this.workerIndex, reason);
                    this.currentProxy = nextProxy;
                    console.log(`🔄 ${tag} Đã lỗi 5 lần liên tiếp không lấy được captcha -> Đổi riêng Camoufox này sang Proxy mới: ${nextProxy ? nextProxy.chromeFlag : 'Trực tiếp'}`);
                }

                const proxyInfo = this.assignedProxy || proxyManager.getWorkerProxy(this.workerIndex) || proxyManager.getCurrentProxy();
                this.currentProxy = proxyInfo;

                // 2. Tăng resetCount để kích hoạt bộ sinh vân tay & thông số mới tinh
                this.resetCount = (this.resetCount || 0) + 1;
                const preset = generateCleanFingerprint(this.workerIndex, this.resetCount);
                this.fingerprintProfile = preset;

                // 3. Nếu trình duyệt vẫn đang chạy -> Giữ nguyên cửa sổ, chỉ đóng tab & context cũ, xóa sạch dữ liệu và mở tab mới
                if (this.browser && this.browser.isConnected()) {
                    console.log(`📑 ${tag} Giữ nguyên trình duyệt: Đóng tab cũ, xóa sạch session/cache/data & mở tab mới với vân tay mới [${preset.name}]...`);
                    this.updateStatus('resetting', `${tag} Đóng tab cũ, xóa sạch dữ liệu & tạo vân tay mới...`);

                    // Đóng tab cũ
                    if (this.page && !this.page.isClosed()) {
                        await this.page.close().catch(() => {});
                    }
                    this.page = null;

                    // Đóng context cũ -> Xóa sạch 100% cookies, cache, storage, indexedDB, localStorage của tab cũ
                    if (this.context) {
                        await this.context.close().catch(() => {});
                        this.context = null;
                    }

                    // Cấu hình context mới với các thông số vân tay mới sạch hoàn toàn
                    const contextOptions = {
                        os: preset.os,
                        screen: preset.screen,
                        hardwareConcurrency: preset.hardwareConcurrency,
                        deviceMemory: preset.deviceMemory,
                        enable_cache: false
                    };
                    if (proxyInfo) {
                        contextOptions.proxy = {
                            server: `${proxyInfo.protocol || 'http'}://${proxyInfo.host}:${proxyInfo.port}`,
                            username: proxyInfo.username || undefined,
                            password: proxyInfo.password || undefined
                        };
                    }

                    // Tạo context mới và mở tab mới trên chính trình duyệt đang chạy
                    const { NewContext } = await loadCamoufox();
                    this.context = await NewContext(this.browser, contextOptions);
                    this.page = await this.context.newPage();

                    this.page.setDefaultTimeout(35000);
                    this.page.setDefaultNavigationTimeout(60000);

                    // Điều hướng tab mới đến Google Flow (có cơ chế chờ proxy & F5 thử lại liên tục)
                    await this.navigateToFlowWithRetry(5, 3000);

                    this.consecutiveErrors = 0;
                    this.isReady = true;
                    this.lastError = null;
                    console.log(`✅ ${tag} Tab mới Camoufox đã sẵn sàng với Fingerprint: ${preset.name}!`);
                    this.updateStatus('ready', proxyInfo ? `Camoufox sẵn sàng [Proxy: ${proxyInfo.chromeFlag}]` : 'Camoufox đã sẵn sàng');
                    return true;
                } else {
                    // Nếu trình duyệt chưa mở hoặc đã bị đóng ngoài ý muốn -> Mở lại
                    console.log(`🦊 ${tag} Trình duyệt chưa mở hoặc bị đóng, tiến hành khởi động lại...`);
                    await this.close();
                    await this.sleep(1000);
                    await this.initBrowser(true);
                    return this.isReady;
                }
            } catch (err) {
                console.error(`❌ ${tag} Lỗi khi làm mới tab/vân tay:`, err.message);
                this.lastError = err.message;
                // Nếu gặp lỗi khi tạo tab mới, fallback khởi động lại trình duyệt
                try {
                    await this.close();
                    await this.sleep(1000);
                    await this.initBrowser(true);
                } catch (_) {}
                return this.isReady;
            } finally {
                this._resetting = false;
                this._resetPromise = null;
                this._pump();
            }
        })();
        return this._resetPromise;
    }

    getCaptchaToken(action = 'IMAGE_GENERATION') {
        if (!this.page || !this.isReady) {
            return Promise.resolve(null);
        }
        return new Promise((resolve) => {
            this._queue.push({ action, resolve, epoch: require('./flowControl').getEpoch() });
            this._pump();
        });
    }

    async _pump() {
        if (this._pumping || this._resetting) return;
        this._pumping = true;
        try {
            while (this._queue.length > 0 && !this._resetting) {
                await this.sleep(10);
                const epoch = require('./flowControl').getEpoch();
                this._queue = this._queue.filter(item => {
                    if (item.epoch === epoch) return true;
                    item.resolve(null); return false;
                });
                if (!this._queue.length) break;

                const configured = Number(process.env.FLOW_CAPTCHA_BATCH_SIZE || 4);
                const batchSize = Number.isInteger(configured) && configured >= 1 && configured <= 25 ? configured : 4;
                const batch = this._queue.splice(0, batchSize);
                const actions = batch.map(b => b.action);
                let tokens = [];
                try {
                    tokens = await this._fetchBatch(actions);
                } catch (error) {
                    console.error(`❌ [Camoufox #${this.workerIndex + 1}] Lỗi lấy token: ${error.message}`);
                    this.lastError = error.message;
                    tokens = actions.map(() => null);
                }

                let okCount = 0;
                batch.forEach((b, i) => {
                    const t = tokens[i];
                    if (t && t.length > 50) okCount++;
                    b.resolve(t && t.length > 50 ? t : null);
                });

                if (okCount > 0) {
                    this.consecutiveErrors = 0;
                    this.lastError = null;
                    this.updateStatus('success', `Đã lấy ${okCount}/${batch.length} token Captcha`);
                } else {
                    this.consecutiveErrors++;
                    this.updateStatus('resetting', `Lỗi captcha -> Xóa full data & reset phiên Camoufox...`);
                    await this.clearAndReload('captcha_error');
                }
            }
        } finally {
            this._pumping = false;
        }
    }

    async _fetchBatch(actions) {
        if (!this.page || this.page.isClosed()) throw new Error('Trình duyệt Camoufox đã đóng');

        return await this.page.evaluate(async ({ siteKey, actionsList }) => {
            function hasEnterprise() {
                return (typeof window.__flow_real_execute === 'function') || (
                    typeof grecaptcha !== 'undefined' &&
                    grecaptcha.enterprise &&
                    typeof grecaptcha.enterprise.execute === 'function'
                );
            }

            function loadEnterpriseScript() {
                return new Promise((resolve, reject) => {
                    const scriptId = 'avx-recaptcha-enterprise';
                    const old = document.getElementById(scriptId);
                    if (old) {
                        if (hasEnterprise()) return resolve();
                        old.addEventListener('load', resolve, { once: true });
                        old.addEventListener('error', () => reject(new Error('Lỗi tải enterprise.js')), { once: true });
                        return;
                    }

                    const tag = document.createElement('script');
                    tag.id = scriptId;
                    tag.src = 'https://www.google.com/recaptcha/enterprise.js?trustedtypes=true&render=' + encodeURIComponent(siteKey) + '&avx=' + Date.now();
                    tag.async = true;
                    tag.defer = true;
                    tag.onload = () => resolve();
                    tag.onerror = () => reject(new Error('Lỗi kết nối tải enterprise.js'));
                    (document.head || document.documentElement).appendChild(tag);
                });
            }

            async function ensureEnterpriseReady() {
                if (hasEnterprise()) return;
                try {
                    await loadEnterpriseScript();
                } catch (_) {}

                for (let i = 0; i < 40; i++) {
                    if (hasEnterprise()) return;
                    await new Promise(r => setTimeout(r, 150));
                }
            }

            await ensureEnterpriseReady();

            const executeFn = (typeof window.__flow_real_execute === 'function')
                ? window.__flow_real_execute
                : (window.grecaptcha && window.grecaptcha.enterprise && window.grecaptcha.enterprise.execute);

            if (typeof executeFn !== 'function') {
                return actionsList.map(() => null);
            }

            // Gọi song song lấy token cho từng action
            const promises = actionsList.map(action => {
                return new Promise(resolve => {
                    const timer = setTimeout(() => resolve(null), 25000);
                    try {
                        const res = executeFn(siteKey, { action });
                        if (res && typeof res.then === 'function') {
                            res.then(token => {
                                clearTimeout(timer);
                                resolve(token || null);
                            }).catch(() => {
                                clearTimeout(timer);
                                resolve(null);
                            });
                        } else {
                            clearTimeout(timer);
                            resolve(null);
                        }
                    } catch (_) {
                        clearTimeout(timer);
                        resolve(null);
                    }
                });
            });

            return await Promise.all(promises);
        }, { siteKey: SITE_KEY, actionsList: actions });
    }

    async handleConsecutiveErrors() {
        if (this.consecutiveErrors >= MAX_CONSECUTIVE_ERRORS) {
            console.warn(`⚠️ [Camoufox #${this.workerIndex + 1}] Bị lỗi ${MAX_CONSECUTIVE_ERRORS} lần liên tiếp không lấy được captcha -> Đổi proxy riêng cho Camoufox này & làm mới...`);
            this.updateStatus('error_reset', `Lỗi ${MAX_CONSECUTIVE_ERRORS} lần liên tiếp -> Đổi proxy riêng & reset...`);
            await this.clearAndReload('consecutive_errors');
        }
    }
}

module.exports = CamoufoxTokenFetcher;
