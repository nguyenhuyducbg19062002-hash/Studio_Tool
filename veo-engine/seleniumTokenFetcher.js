// seleniumTokenFetcher.js - Trình duyệt Selenium điều khiển Chrome giải Captcha Google Flow
if (process.platform === 'win32' && !process.env.UTF8_CHCP_DONE) {
    process.env.UTF8_CHCP_DONE = '1';
    try {
        require('child_process').execSync('chcp 65001>nul', { stdio: 'ignore' });
    } catch (_) {}
}

const { Builder, By, until } = require('selenium-webdriver');
const chrome = require('selenium-webdriver/chrome');

const GOOGLE_FLOW_URL = "https://flow.google.com/";
const SITE_KEY = "6LdsFiUsAAAAAIjVDZcuLhaHiDn5nnHVXVRQGeMV";
const MAX_CONSECUTIVE_ERRORS = 5;

class SeleniumTokenFetcher {
    constructor(options = {}) {
        if (typeof options === 'number') options = { workerIndex: options };
        this.workerIndex = options.workerIndex || 0;
        this.assignedProxy = options.proxy || null;
        this.driver = null;
        this.relay = null;
        this.isReady = false;
        this.consecutiveErrors = 0;
        this.successiveTokens = 0;
        this.statusCallback = null;
        this._queue = [];          // hàng đợi yêu cầu captcha
        this._pumping = false;
        this._resetting = false;
        this.lastError = null;
        this.currentProxy = null;
        this._resetPromise = null;
        this.resetCount = 0;
        this.currentDataDir = null;
    }

    setStatusCallback(cb) {
        this.statusCallback = cb;
    }

    updateStatus(status, message) {
        if (this.statusCallback) {
            this.statusCallback({ status, message, timestamp: Date.now(), workerIndex: this.workerIndex });
        }
    }

    async initBrowser(allowRestartOnFail = true) {
        this._closed = false;
        const epoch = require('./flowControl').getEpoch();
        try {
            const proxyManager = require('./proxyManager');
            await proxyManager.ensureProviders();
            const proxyInfo = this.assignedProxy || proxyManager.getWorkerProxy(this.workerIndex) || proxyManager.getCurrentProxy();
            this.currentProxy = proxyInfo;
            const tag = `[Chrome #${this.workerIndex + 1}]`;

            if (proxyInfo) {
                console.log(`🌐 ${tag} Đang khởi tạo Chrome với Selenium [Proxy: ${proxyInfo.chromeFlag}]...`);
                this.updateStatus('init', `${tag} Khởi động Chrome qua Proxy ${proxyInfo.chromeFlag}...`);
            } else {
                console.log(`🌐 ${tag} Đang khởi tạo Chrome với Selenium (Trực tiếp, không dùng proxy)...`);
                this.updateStatus('init', `${tag} Khởi động Chrome trực tiếp...`);
            }

            const options = new chrome.Options();
            const fs = require('fs'), path = require('path');
            const chromeBinary = [
                process.env.CHROME_BIN,
                process.env.GOOGLE_CHROME_BIN,
                'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
                'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
                path.join(process.env.LOCALAPPDATA || '', 'Google', 'Chrome', 'Application', 'chrome.exe'),
                'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
                'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
                ...require('./appPaths').unixBrowsers()
            ].find(candidate => candidate && fs.existsSync(candidate));
            if (chromeBinary) options.setChromeBinaryPath(chromeBinary);

            // Cấu hình Proxy cho Chrome captcha:
            // - Nếu có proxy cấu hình: dùng DynamicProxyRelay (127.0.0.1) để đổi proxy realtime không cần restart
            // - Nếu KHÔNG có proxy: KHÔNG thêm --proxy-server để Chrome tự dùng proxy hệ thống (cài full máy)
            if (proxyInfo) {
                const DynamicProxyRelay = require('./dynamicProxyRelay');
                if (this.relay) {
                    try { await this.relay.close(); } catch (_) {}
                }
                this.relay = new DynamicProxyRelay({
                    workerIndex: this.workerIndex,
                    proxy: proxyInfo,
                    log: (msg) => console.log(msg)
                });
                const relayPort = await this.relay.start();
                options.addArguments(`--proxy-server=http://127.0.0.1:${relayPort}`);
                options.addArguments('--proxy-bypass-list=<-loopback>');
                console.log(`🔀 ${tag} Dùng DynamicProxyRelay cổng ${relayPort} -> ${proxyInfo.chromeFlag}`);
            } else {
                // Không có proxy riêng -> dùng proxy hệ thống (nếu cài full máy)
                if (this.relay) {
                    try { await this.relay.close(); } catch (_) {}
                    this.relay = null;
                }
                console.log(`🌐 ${tag} Không có proxy riêng -> Chrome dùng proxy hệ thống (nếu có)`);
            }

            // Cấu hình Profile riêng cho Chrome captcha (không dùng chung với profile tài khoản đăng nhập)
            this.resetCount = this.resetCount || 0;
            const workerDataDir = path.join(require('./appPaths').WRITE_DIR, 'data', 'captcha_profiles', `worker_${this.workerIndex}`);
            this.currentDataDir = workerDataDir;
            if (!fs.existsSync(workerDataDir)) {
                try { fs.mkdirSync(workerDataDir, { recursive: true }); } catch (_) {}
            }

            // Xóa file lock cũ nếu có giống profileManager
            for (const lock of ['SingletonLock', 'SingletonSocket']) {
                try {
                    const p = path.join(workerDataDir, lock);
                    if (fs.existsSync(p)) fs.unlinkSync(p);
                } catch (_) {}
            }

            // Tự động dọn dẹp sạch cache và lịch sử duyệt web cũ của worker (tương đương Ctrl + H)
            try {
                require('./profileManager').cleanBrowsingData(workerDataDir);
            } catch (_) {}

            // Làm sạch trạng thái exit của Chrome trong Preferences để không kích hoạt Crash Recovery Mode
            const prefsPath = path.join(workerDataDir, 'Default', 'Preferences');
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

            // Cấu hình Arguments Chrome sạch chuẩn như Profile người dùng thật (không dùng cờ bot gây phát hiện như --disable-gpu)
            options.addArguments(`--user-data-dir=${workerDataDir}`);
            options.addArguments('--profile-directory=Default');
            options.addArguments('--disable-blink-features=AutomationControlled');
            options.excludeSwitches('enable-automation');
            options.excludeSwitches('enable-logging');
            options.addArguments('--no-first-run');
            options.addArguments('--no-default-browser-check');
            options.addArguments('--disable-search-engine-choice-screen');
            options.addArguments('--disable-features=Translate,OptimizationGuideModelDownloading,OptimizationHintsUI,PrivacySandboxSettings4');
            options.addArguments('--disable-session-crashed-bubble');
            options.addArguments('--hide-crash-restore-bubble');
            options.addArguments('--password-store=basic');
            options.addArguments('--lang=vi-VN,vi,en-US,en');

            // Cửa sổ phân bổ hợp lý, kích thước chuẩn
            const posX = 60 + (this.workerIndex * 50);
            const posY = 50 + (this.workerIndex * 35);
            options.addArguments(`--window-position=${posX},${posY}`);
            options.addArguments('--window-size=1200,850');

            const serviceBuilder = new chrome.ServiceBuilder();
            if (process.platform === 'win32') {
                serviceBuilder.loggingTo('NUL');
            } else {
                serviceBuilder.loggingTo('/dev/null');
            }

            this.driver = await new Builder()
                .forBrowser('chrome')
                .setChromeService(serviceBuilder)
                .setChromeOptions(options)
                .build();

            // Đăng ký proxy credentials qua CDP nếu proxy có auth
            if (proxyInfo && proxyInfo.hasAuth && typeof this.driver.register === 'function') {
                try {
                    await this.driver.register(proxyInfo.username, proxyInfo.password);
                } catch (_) {}
            }

            // executeAsyncScript cần timeout riêng; nếu không ChromeDriver có thể
            // trả về quá sớm hoặc treo vô hạn khi reCAPTCHA chưa gọi callback.
            await this.driver.manage().setTimeouts({ script: 30000, pageLoad: 60000 });

            // Preload CDP script chặn mọi hành vi hijack reCAPTCHA của Google Flow Angular frontend
            try {
                await this.driver.sendAndGetDevToolsCommand('Page.addScriptToEvaluateOnNewDocument', {
                    source: `
                        (function() {
                            try {
                                Object.defineProperty(navigator, 'webdriver', { get: () => undefined });
                            } catch (_) {}

                            window.__flow_real_execute = null;
                            let _grecaptcha = undefined;
                            Object.defineProperty(window, 'grecaptcha', {
                                configurable: true,
                                enumerable: true,
                                get() { return _grecaptcha; },
                                set(gVal) {
                                    _grecaptcha = gVal;
                                    if (gVal) {
                                        let _enterprise = gVal.enterprise;
                                        Object.defineProperty(gVal, 'enterprise', {
                                            configurable: true,
                                            enumerable: true,
                                            get() { return _enterprise; },
                                            set(eVal) {
                                                _enterprise = eVal;
                                                if (eVal) {
                                                    let _execute = eVal.execute;
                                                    if (typeof _execute === 'function' && !window.__flow_real_execute) {
                                                        window.__flow_real_execute = _execute.bind(eVal);
                                                    }
                                                    Object.defineProperty(eVal, 'execute', {
                                                        configurable: true,
                                                        enumerable: true,
                                                        get() { return window.__flow_real_execute || _execute; },
                                                        set(fn) {
                                                            if (typeof fn === 'function') {
                                                                const fnStr = fn.toString();
                                                                if (!window.__flow_real_execute && !fnStr.includes('extension_hijack_detected')) {
                                                                    window.__flow_real_execute = fn.bind(eVal);
                                                                }
                                                            }
                                                            _execute = fn;
                                                        }
                                                    });
                                                }
                                            }
                                        });
                                    }
                                }
                            });
                        })();
                    `
                });
            } catch (errCdp) {
                console.warn('⚠️ Lỗi cấu hình CDP preload script:', errCdp.message);
            }

            // Điều hướng tới Google Flow với cơ chế chờ proxy bắt nhịp và F5 thử lại liên tục 10 lần
            await this.navigateToFlowWithRetry(10, 2500);
            if (this._closed || require('./flowControl').getEpoch() !== epoch) return false;
            this.isReady = true;
            this.lastError = null;
            console.log("✅ Trình duyệt đã sẵn sàng!");
            this.updateStatus('ready', proxyInfo ? `Trình duyệt giải captcha sẵn sàng [Proxy: ${proxyInfo.chromeFlag}]` : 'Trình duyệt giải captcha đã sẵn sàng');
            return true;
        } catch (error) {
            if (this._closed || require('./flowControl').getEpoch() !== epoch || error.message === 'STOPPED_BY_USER') { this.isReady = false; return false; }
            const tag = `[Chrome #${this.workerIndex + 1}]`;

            // Nếu F5 lại 10 lần không được: Tắt Chrome và mở lại một lần nữa
            if (allowRestartOnFail) {
                console.warn(`⚠️ ${tag} Đã F5 10 lần không được. Tiến hành TẮT VÀ MỞ LẠI Chrome...`);
                this.updateStatus('restarting', `${tag} F5 10 lần thất bại -> Tắt mở lại Chrome...`);
                if (this.driver) {
                    try { await this.driver.quit(); } catch (_) {}
                    this.driver = null;
                }
                await this.sleep(2000);
                if (this._closed || require('./flowControl').getEpoch() !== epoch) return false;
                return await this.initBrowser(false);
            }

            // Nếu sau khi tắt mở lại vẫn không được -> Thông báo Proxy ETIMEDOUT
            const timeoutMsg = `Proxy ETIMEDOUT: Hết thời gian chờ kết nối (Đã F5 10 lần & tắt mở lại trình duyệt vẫn không phản hồi)`;
            console.error(`❌ ${tag} ${timeoutMsg}`);
            this.lastError = timeoutMsg;
            if (this.driver) {
                try { await this.driver.quit(); } catch (_) {}
                this.driver = null;
            }
            this.isReady = false;
            this.updateStatus('error', timeoutMsg);
            return false;
        }
    }

    // Chờ Google Flow tải xong với fast polling (không sleep cứng, phản hồi tức thì ngay khi ready)
    async waitForFlowReady(timeoutMs = 5000) {
        if (!this.driver) return false;
        const start = Date.now();
        while (Date.now() - start < timeoutMs) {
            if (this._closed) return false;
            try {
                const state = await this.driver.executeScript(`
                    return {
                        url: window.location.href,
                        title: document.title,
                        readyState: document.readyState,
                        hasEnterprise: (typeof window.__flow_real_execute === 'function') || (
                            typeof grecaptcha !== 'undefined' &&
                            grecaptcha.enterprise &&
                            typeof grecaptcha.enterprise.execute === 'function'
                        ),
                        isErr: document.body ? (
                            document.body.innerText.includes('ERR_TUNNEL_CONNECTION_FAILED') ||
                            document.body.innerText.includes('ERR_PROXY_CONNECTION_FAILED') ||
                            document.body.innerText.includes('ERR_CONNECTION_RESET') ||
                            document.body.innerText.includes('ERR_TIMED_OUT') ||
                            document.body.innerText.includes('This site can’t be reached') ||
                            document.body.innerText.includes('Không thể truy cập trang web này')
                        ) : false
                    };
                `);
                if (state) {
                    if (state.isErr || (state.url && state.url.startsWith('chrome-error://'))) {
                        throw new Error(`Chrome chưa tải được trang (Title: "${state.title}", URL: ${state.url})`);
                    }
                    if (state.readyState === 'complete' || state.readyState === 'interactive' || state.hasEnterprise) {
                        return true;
                    }
                }
            } catch (e) {
                if (e.message && e.message.includes('Chrome chưa tải được trang')) throw e;
            }
            await this.sleep(40);
        }
        return true;
    }

    // Điều hướng tới Google Flow kèm cơ chế tự động chờ proxy và F5 thử lại nhanh nếu gặp sự cố kết nối
    async navigateToFlowWithRetry(maxRetries = 10, retryDelayMs = 500) {
        const tag = `[Chrome #${this.workerIndex + 1}]`;
        const control = require('./flowControl'), epoch = control.getEpoch(), driver = this.driver;
        const check = () => {
            if (this._closed || this.driver !== driver || control.getEpoch() !== epoch) throw new Error('STOPPED_BY_USER');
        };
        let lastErr = null;

        for (let attempt = 1; attempt <= maxRetries; attempt++) {
            check();
            try {
                if (attempt === 1) {
                    console.log(`📱 ${tag} Đang truy cập Google Flow...`);
                    this.updateStatus('navigating', `${tag} Đang truy cập Google Flow...`);
                    await this.driver.get(GOOGLE_FLOW_URL);
                } else {
                    console.log(`🔄 ${tag} F5 tải lại Google Flow (Lần ${attempt}/${maxRetries})...`);
                    this.updateStatus('navigating', `${tag} F5 thử lại (${attempt}/${maxRetries})...`);
                    try {
                        await this.driver.navigate().refresh();
                    } catch (_) {
                        await this.driver.get(GOOGLE_FLOW_URL);
                    }
                }

                // Chờ nhanh trang tải xong bằng fast polling
                await this.waitForFlowReady(4000);

                check();
                console.log(`✅ ${tag} Đã kết nối thành công tới Google Flow!`);
                return true;
            } catch (err) {
                check();
                lastErr = err;
                const errShort = (err.message || '').split('\n')[0].substring(0, 150);
                if (attempt < maxRetries) {
                    console.warn(`⚠️ ${tag} Lần ${attempt}/${maxRetries} chưa kết nối được (${errShort}). Chờ ${retryDelayMs}ms rồi F5 tải lại...`);
                    this.updateStatus('waiting_proxy', `${tag} Chờ ${retryDelayMs}ms F5 lại (${attempt}/${maxRetries})...`);
                    await this.sleep(retryDelayMs);
                } else {
                    console.error(`❌ ${tag} Đã thử F5 ${maxRetries} lần nhưng proxy vẫn chưa vào được Google Flow: ${errShort}`);
                    throw lastErr;
                }
            }
        }
        return false;
    }

    // Lấy IP công cộng thực tế mà trình duyệt Chrome đang sử dụng ra ngoài Internet (qua Proxy hệ thống hoặc Proxy riêng)
    async getBrowserPublicIp() {
        if (!this.driver || !this.isReady) return null;
        try {
            const res = await this.driver.executeAsyncScript(`
                const done = arguments[arguments.length - 1];
                const t0 = Date.now();
                fetch('https://api.ipify.org?format=json')
                    .then(r => r.json())
                    .then(d => {
                        const ip = d && d.ip ? d.ip : null;
                        if (!ip) throw new Error('No IP');
                        fetch('http://ip-api.com/json/' + ip + '?fields=query,country,city,isp,status')
                            .then(r2 => r2.json())
                            .then(d2 => done({
                                ip: ip,
                                country: d2.country || '',
                                city: d2.city || '',
                                isp: d2.isp || '',
                                latencyMs: Date.now() - t0,
                                success: true
                            }))
                            .catch(() => done({ ip: ip, latencyMs: Date.now() - t0, success: true }));
                    })
                    .catch(() => {
                        fetch('http://ip-api.com/json/?fields=query,country,city,isp,status')
                            .then(r => r.json())
                            .then(d => done({ ip: d.query || null, country: d.country || '', city: d.city || '', isp: d.isp || '', latencyMs: Date.now() - t0, success: !!d.query }))
                            .catch(e => done({ ip: null, error: e.message, success: false }));
                    });
            `);
            return res && res.success && res.ip ? res : null;
        } catch (_) {
            return null;
        }
    }

    // Xóa tất cả lịch sử duyệt web và data (Ctrl+H / All Time) siêu tốc
    async performFullChromeDataClear() {
        if (!this.driver) return false;
        const driver = this.driver, version = this.sessionVersion;
        const control = require('./flowControl'), epoch = control.getEpoch();
        const valid = () => !this._closed && this.driver === driver && this.sessionVersion === version && control.getEpoch() === epoch;
        const tag = `[Chrome #${this.workerIndex + 1}]`;
        const utils = require('./utils');
        try {
            console.log(`\n🧹 ${tag} Xóa tất cả lịch sử và data (Ctrl+H / All Time)...`);
            if (typeof utils.logDebug === 'function') {
                utils.logDebug(`🧹 ${tag} Xóa tất cả lịch sử và data (Ctrl+H / All Time)...`);
            }
            this.updateStatus('resetting', `${tag} Xóa tất cả lịch sử và data (Ctrl+H - All Time)...`);

            // 1. Dùng lệnh CDP xóa tức thì 100% Cache, Cookies, Storage các origin liên quan (tốc độ ~5ms)
            try {
                await Promise.allSettled([
                    this.driver.sendAndGetDevToolsCommand('Network.clearBrowserCache'),
                    this.driver.sendAndGetDevToolsCommand('Network.clearBrowserCookies'),
                    this.driver.sendAndGetDevToolsCommand('Storage.clearDataForOrigin', { origin: 'https://flow.google.com', storageTypes: 'all' }),
                    this.driver.sendAndGetDevToolsCommand('Storage.clearDataForOrigin', { origin: 'https://www.google.com', storageTypes: 'all' }),
                    this.driver.sendAndGetDevToolsCommand('Storage.clearDataForOrigin', { origin: 'https://recaptcha.net', storageTypes: 'all' })
                ]);
            } catch (_) {}

            if (!valid()) return false;

            // 2. Điều hướng đến trang Xóa dữ liệu duyệt web Chrome (chrome://settings/clearBrowserData)
            try {
                await this.driver.get('chrome://settings/clearBrowserData');
            } catch (_) {}
            if (!valid()) return false;

            // 3. Tương tác trực tiếp và cực nhanh với giao diện Xóa dữ liệu Chrome Settings (Ctrl+H -> All Time -> Xóa tất cả)
            const clearRes = await this.driver.executeAsyncScript(`
                const done = arguments[arguments.length - 1];
                const startTime = Date.now();
                const timeoutMs = 1200;

                function findAllDeep(root, predicate, res = []) {
                    if (!root) return res;
                    try {
                        if (predicate(root)) res.push(root);
                        const children = root.querySelectorAll ? Array.from(root.querySelectorAll('*')) : [];
                        for (const el of children) {
                            if (predicate(el)) res.push(el);
                            if (el.shadowRoot) {
                                findAllDeep(el.shadowRoot, predicate, res);
                            }
                        }
                    } catch (_) {}
                    return res;
                }

                function findDeep(root, predicate) {
                    if (!root) return null;
                    try {
                        if (predicate(root)) return root;
                        const children = root.querySelectorAll ? Array.from(root.querySelectorAll('*')) : [];
                        for (const el of children) {
                            if (predicate(el)) return el;
                            if (el.shadowRoot) {
                                const found = findDeep(el.shadowRoot, predicate);
                                if (found) return found;
                            }
                        }
                    } catch (_) {}
                    return null;
                }

                function configureClearOptions() {
                    // 1. Chọn khoảng thời gian "All time" (Mọi lúc / Từ trước đến nay) trên dropdown
                    try {
                        const dropdowns = findAllDeep(document.body, el => {
                            const id = (el.id || '').toLowerCase();
                            const tag = (el.tagName || '').toLowerCase();
                            return id.includes('clearfrom') || tag === 'settings-dropdown-menu' || tag === 'select';
                        });
                        for (const dd of dropdowns) {
                            const sel = dd.tagName.toLowerCase() === 'select' 
                                ? dd 
                                : (dd.shadowRoot ? dd.shadowRoot.querySelector('select') : dd.querySelector('select'));
                            if (sel) {
                                sel.value = '4'; // 4 = All time
                                if (sel.options && sel.options.length) {
                                    for (let i = 0; i < sel.options.length; i++) {
                                        const opt = sel.options[i];
                                        const txt = (opt.text || '').toLowerCase();
                                        if (opt.value === '4' || txt.includes('all') || txt.includes('mọi') || txt.includes('trước đến nay')) {
                                            sel.selectedIndex = i;
                                            break;
                                        }
                                    }
                                }
                                sel.dispatchEvent(new Event('input', { bubbles: true, composed: true }));
                                sel.dispatchEvent(new Event('change', { bubbles: true, composed: true }));
                            }
                        }
                    } catch (_) {}

                    // 2. TÍCH CHỌN TẤT CẢ CÁC MỤC (Lịch sử, Cookie, Cache, Toàn bộ data)
                    try {
                        const checkboxes = findAllDeep(document.body, el => {
                            const tag = (el.tagName || '').toLowerCase();
                            return tag === 'cr-checkbox' || (tag === 'input' && el.type === 'checkbox');
                        });
                        for (const cb of checkboxes) {
                            try {
                                if (!cb.checked) {
                                    cb.checked = true;
                                    cb.dispatchEvent(new Event('change', { bubbles: true, composed: true }));
                                    try { cb.click(); } catch (_) {}
                                }
                            } catch (_) {}
                        }
                    } catch (_) {}
                }

                let attempts = 0;
                const interval = setInterval(() => {
                    attempts++;
                    try {
                        configureClearOptions();

                        // Tìm nút xác nhận xóa dữ liệu
                        const confirmBtn = findDeep(document.body, el => {
                            if (!el) return false;
                            const id = (el.id || '').toLowerCase();
                            if (id === 'clearbrowsingdataconfirm') return true;
                            const tag = (el.tagName || '').toLowerCase();
                            const txt = (el.textContent || '').trim().toLowerCase();
                            if (tag === 'cr-button' || tag === 'button') {
                                if (txt === 'clear data' || txt === 'xóa dữ liệu' || txt === 'delete data' ||
                                    txt.includes('delete from this device') || 
                                    (txt.includes('clear') && !txt.includes('cancel')) ||
                                    (txt.includes('xóa') && !txt.includes('hủy'))) {
                                    return true;
                                }
                            }
                            return false;
                        });

                        if (confirmBtn) {
                            const isDisabled = confirmBtn.disabled || 
                                               confirmBtn.hasAttribute('disabled') || 
                                               confirmBtn.getAttribute('aria-disabled') === 'true';
                            if (!isDisabled) {
                                clearInterval(interval);
                                try {
                                    confirmBtn.click();
                                    if (confirmBtn.shadowRoot) {
                                        const innerBtn = confirmBtn.shadowRoot.querySelector('button');
                                        if (innerBtn) innerBtn.click();
                                    }
                                } catch (_) {
                                    confirmBtn.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, composed: true, view: window }));
                                }
                                return done({ success: true, method: 'confirm_clicked', text: (confirmBtn.textContent || '').trim(), attempts });
                            }
                        }

                        if (Date.now() - startTime > timeoutMs) {
                            clearInterval(interval);
                            const dialog = findDeep(document.body, el => (el.id || '').toLowerCase().includes('clearbrowsingdatadialog'));
                            if (dialog) {
                                dialog.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, composed: true }));
                            }
                            return done({ success: true, reason: 'timeout_or_submitted', attempts, elapsed: Date.now() - startTime });
                        }
                    } catch (err) {
                        clearInterval(interval);
                        return done({ success: false, error: err.message, attempts });
                    }
                }, 30);
            `);

            if (!valid()) return false;
            console.log(`🧹 ${tag} Đã xóa sạch tất cả lịch sử và data Chrome:`, clearRes);
            if (typeof utils.logDebug === 'function') {
                utils.logDebug(`🧹 ${tag} Đã xóa sạch tất cả lịch sử và data Chrome: ${JSON.stringify(clearRes)}`);
            }
        } catch (errNav) {
            if (!valid()) return false;
            console.warn(`⚠️ ${tag} Thông báo clearBrowserData:`, errNav.message);
        }

        return true;
    }

    // F5 tải lại Google Flow hoặc điều hướng nhanh
    async refreshOrNavigateToFlow() {
        if (!this.driver) return false;
        const control = require('./flowControl'), epoch = control.getEpoch(), driver = this.driver;
        const valid = () => !this._closed && this.driver === driver && control.getEpoch() === epoch;
        const tag = `[Chrome #${this.workerIndex + 1}]`;
        try {
            console.log(`🔄 ${tag} Đang F5 / tải lại Google Flow siêu tốc...`);
            this.updateStatus('navigating', `${tag} F5 tải lại Google Flow...`);

            // Đóng các tab phụ nếu có để giữ đúng 1 tab sạch
            try {
                const handles = await this.driver.getAllWindowHandles();
                if (handles.length > 1) {
                    const keep = handles[0];
                    for (let i = 1; i < handles.length; i++) {
                        try {
                            await this.driver.switchTo().window(handles[i]);
                            await this.driver.close();
                        } catch (_) {}
                    }
                    await this.driver.switchTo().window(keep);
                }
            } catch (_) {}

            if (!valid()) return false;

            // F5 hoặc điều hướng lại Google Flow
            let currentUrl = '';
            try { currentUrl = await this.driver.getCurrentUrl(); } catch (_) {}
            if (currentUrl && currentUrl.includes('flow.google.com')) {
                try {
                    await this.driver.navigate().refresh();
                } catch (_) {
                    await this.driver.get(GOOGLE_FLOW_URL);
                }
            } else {
                await this.driver.get(GOOGLE_FLOW_URL);
            }

            // Chờ nhanh Google Flow tải xong với fast polling
            await this.waitForFlowReady(4000);

            this.consecutiveErrors = 0;
            this.lastError = null;
            this.isReady = true;
            console.log(`✅ ${tag} Đã xóa tất cả data và F5 tải lại Google Flow thành công! Sẵn sàng cấp token.`);
            this.updateStatus('ready', this.currentProxy ? `Chrome sẵn sàng [Proxy: ${this.currentProxy.chromeFlag}]` : 'Chrome đã sẵn sàng');
            return true;
        } catch (err) {
            if (!valid()) return false;
            console.error(`❌ ${tag} Lỗi khi F5 / tải lại Google Flow:`, err.message);
            throw err;
        }
    }

    // Đóng tab cũ và mở tab mới nếu cần, hoặc làm mới nhanh tab Flow
    async closeOldTabsAndOpenCleanTab() {
        return await this.refreshOrNavigateToFlow();
    }

    // Xóa toàn bộ dữ liệu duyệt web (All Time) và quay lại tab Flow
    async clearBrowsingDataAndRefresh() {
        return await this.clearAndReload('clear_browsing_data');
    }

    // Khi Flow chặn, lỗi hoặc làm mới: XÓA FULL DATA NHƯ CÀI ĐẶT CHROME & F5 LẠI FLOW SIÊU TỐC
    clearAndReload(reason = 'error') {
        if (this._resetPromise) return this._resetPromise;
        if (this._closed) return Promise.resolve(false);
        const control = require('./flowControl'), epoch = control.getEpoch();
        const valid = () => !this._closed && control.getEpoch() === epoch;
        this._resetPromise = (async () => {
            this.sessionVersion = (this.sessionVersion || 0) + 1;
            if (!this.poolManaged) require('./captchaGeneration').beginReset();
            this._resetting = true;
            this.isReady = false;
            const tag = `[Chrome #${this.workerIndex + 1}]`;
            console.log(`\n🧹 ${tag} LỖI CAPTCHA/RESET -> XÓA TẤT CẢ LỊCH SỬ DATA (CTRL+H ALL TIME) & F5 TẢI LẠI TRANG (Lý do: ${reason})...`);
            this.updateStatus('resetting', `${tag} Xóa full data (Ctrl+H All time) & F5 lại...`);

            try {
                // 1. Tự động xoay Proxy nếu bật: Khi lỗi liên tiếp không lấy được captcha
                const proxyManager = require('./proxyManager');
                if ((reason === 'consecutive_errors' || reason === 'captcha_error' || this.consecutiveErrors >= 3) && proxyManager.hasProxies() && proxyManager.isAutoRotateEnabled()) {
                    const nextProxy = proxyManager.rotateWorkerProxy(this.workerIndex, reason);
                    this.currentProxy = nextProxy;
                    if (this.relay) {
                        this.relay.setProxy(nextProxy);
                    }
                    console.log(`🔄 ${tag} Đổi riêng Chrome này sang Proxy mới: ${nextProxy ? nextProxy.chromeFlag : 'Trực tiếp'}`);
                }

                // 2. Kiểm tra nếu Chrome driver vẫn đang chạy và phản hồi
                let isAlive = false;
                if (this.driver) {
                    try {
                        await this.driver.getWindowHandle();
                        isAlive = true;
                    } catch (_) {
                        isAlive = false;
                    }
                }

                this.resetCount = (this.resetCount || 0) + 1;

                const isHard = reason === 'watchdog_stagnant' || String(reason).includes('restart') || String(reason).includes('hard') || String(reason).includes('watchdog');

                if (isAlive && !isHard) {
                    console.log(`📑 ${tag} Giữ nguyên trình duyệt: Xóa tất cả lịch sử data (Ctrl+H All Time) và F5 tải lại trang Google Flow...`);

                    // 1. Xóa full dữ liệu duyệt web trên chrome://settings/clearBrowserData + CDP storage
                    if (!await this.performFullChromeDataClear() || !valid()) return false;

                    // 2. F5 hoặc điều hướng lại Google Flow siêu tốc
                    await this.refreshOrNavigateToFlow();
                    return valid() && this.isReady;
                } else {
                    // Nếu trình duyệt đã tắt, crash hoặc cần hard restart (Watchdog 2-3 phút): Tắt hẳn Chrome và mở lại từ đầu sạch sẽ
                    console.log(`🛑 ${tag} TẮT HOÀN TOÀN CHROME VÀ MỞ LẠI SẠCH SẼ (Lý do: ${reason})...`);
                    this.updateStatus('restarting', `${tag} Tắt Chrome hoàn toàn & mở lại sạch...`);
                    if (this.driver) {
                        try { await this.driver.quit(); } catch (_) {}
                        this.driver = null;
                    }
                    if (this.relay) {
                        try { await this.relay.close(); } catch (_) {}
                        this.relay = null;
                    }
                    await this.sleep(1000);
                    if (!valid()) return false;
                    await this.initBrowser();
                    return this.isReady;
                }
            } catch (err) {
                if (!valid()) return false;
                console.error(`❌ ${tag} Lỗi khi reset và tạo tab mới:`, err.message);
                this.lastError = err.message;
                try {
                    if (this.driver) {
                        try { await this.driver.quit(); } catch (_) {}
                        this.driver = null;
                    }
                    await this.sleep(1000);
                    if (!valid()) return false;
                    await this.initBrowser();
                } catch (_) {}
                return false;
            } finally {
                this._resetting = false;
                this._resetPromise = null;
                this._pump();
            }
        })();
        return this._resetPromise;
    }

    // Alias an toàn cho _pump()
    pump() {
        return this._pump();
    }

    // Nhận yêu cầu lấy Captcha Token
    getCaptchaToken(action = 'IMAGE_GENERATION') {
        if (!this.driver || !this.isReady) {
            console.warn("⚠️ Trình duyệt chưa sẵn sàng để lấy captcha");
            return Promise.resolve(null);
        }
        const control = require('./flowControl');
        let task;
        return control.wait(() => new Promise(resolve => {
            task = { action, resolve, epoch: control.getEpoch() };
            this._queue.push(task); this._pump();
        }), () => {
            const index = this._queue.indexOf(task);
            if (index >= 0) this._queue.splice(index, 1);
            task?.resolve(null);
        }).catch(error => { if (error.message === 'STOPPED_BY_USER') return null; throw error; });
    }

    async _pump() {
        if (this._pumping || this._resetting) return;
        this._pumping = true;
        try {
            while (this._queue.length > 0 && !this._resetting && !this._closed) {
                await this.sleep(1); // gom thêm yêu cầu đến cùng lúc
                const epoch = require('./flowControl').getEpoch();
                this._queue = this._queue.filter(item => {
                    if (item.epoch === epoch) return true;
                    item.resolve(null); return false;
                });
                if (!this._queue.length) break;
                // Keep Chrome responsive even when hundreds of generation jobs are active.
                const configured = Number(process.env.FLOW_CAPTCHA_BATCH_SIZE || 4);
                const batchSize = Number.isInteger(configured) && configured >= 1 && configured <= 25 ? configured : 4;
                const batch = this._queue.splice(0, batchSize);
                const version = this.sessionVersion, driver = this.driver;
                const actions = batch.map(b => b.action);
                let tokens = [];
                try {
                    tokens = await this._fetchBatch(actions);
                } catch (error) {
                    if (epoch !== require('./flowControl').getEpoch() || version !== this.sessionVersion || this.driver !== driver || this._closed) {
                        batch.forEach(b => b.resolve(null)); continue;
                    }
                    console.error(`❌ Lỗi khi lấy token từ browser: ${error.message}`);
                    this.lastError = error.message;
                    tokens = actions.map(() => null);
                }
                if (epoch !== require('./flowControl').getEpoch() || version !== this.sessionVersion || this.driver !== driver || this._closed) {
                    batch.forEach(b => b.resolve(null)); continue;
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
                    this.successiveTokens = (this.successiveTokens || 0) + okCount;
                    this.updateStatus('success', `Đã lấy ${okCount}/${batch.length} token Captcha (Phiên: ${this.successiveTokens})`);

                    try {
                        const utils = require('./utils');
                        if (typeof utils.logDebug === 'function') {
                            utils.logDebug(`[CAPTCHA] Chrome #${this.workerIndex + 1} cấp ${okCount}/${batch.length} token (${actions.join(', ')}). Tổng cấp liên tiếp: ${this.successiveTokens}`);
                        }
                    } catch (_) {}
                } else {
                    this.consecutiveErrors++;
                    this.successiveTokens = 0;
                    const errMsg = this.lastError || 'Không trích xuất được token Captcha';
                    try {
                        const utils = require('./utils');
                        if (typeof utils.logDebug === 'function') {
                            utils.logDebug(`❌ [CAPTCHA] Chrome #${this.workerIndex + 1} lỗi captcha (${errMsg}) -> Xóa tất cả lịch sử data (Ctrl+H All Time) & F5 lại ngay...`);
                        }
                    } catch (_) {}
                    console.warn(`⚠️ [Chrome #${this.workerIndex + 1}] Bị lỗi captcha (${errMsg}) -> Xóa tất cả lịch sử data (Ctrl+H All Time) & F5 lại ngay...`);
                    this.updateStatus('resetting', `Lỗi captcha (${errMsg}) -> Xóa all data & F5 lại...`);
                    await this.clearAndReload('captcha_error');
                }
            }
        } finally {
            this._pumping = false;
        }
    }

    async _fetchBatch(actions) {
        const script = `
            const done = arguments[arguments.length - 1];
            const SITE_KEY = '${SITE_KEY}';
            const ACTIONS = ${JSON.stringify(actions)};
            let finished = false;

            function finish(value) {
                if (finished) return;
                finished = true;
                done(value);
            }

            function errorText(error) {
                if (!error) return 'Unknown reCAPTCHA error';
                return String(error.message || error);
            }

            function hasEnterprise() {
                return (typeof window.__flow_real_execute === 'function') || (
                    typeof grecaptcha !== 'undefined' &&
                    grecaptcha.enterprise &&
                    typeof grecaptcha.enterprise.execute === 'function'
                );
            }

            function loadEnterpriseScript(force) {
                return new Promise((resolve, reject) => {
                    const scriptId = 'avx-recaptcha-enterprise';
                    const old = document.getElementById(scriptId);
                    if (old && force) old.remove();
                    if (old && !force) {
                        if (hasEnterprise()) return resolve();
                        old.addEventListener('load', resolve, { once: true });
                        old.addEventListener('error', () => reject(new Error('Không tải được enterprise.js')), { once: true });
                        return;
                    }

                    // Nếu trên trang Google Flow đã có thẻ script reCAPTCHA đang nạp và không force:
                    if (!force) {
                        const existingScript = document.querySelector('script[src*="recaptcha"]');
                        if (existingScript) {
                            if (hasEnterprise()) return resolve();
                            existingScript.addEventListener('load', resolve, { once: true });
                            setTimeout(resolve, 3000);
                            return;
                        }
                    }

                    let scriptUrl = 'https://www.google.com/recaptcha/enterprise.js?trustedtypes=true&render=' +
                        encodeURIComponent(SITE_KEY) + '&avx=' + Date.now();
                    try {
                        let policy = null;
                        if (window.trustedTypes) {
                            try {
                                policy = window.trustedTypes.createPolicy('avx-captcha-policy', {
                                    createScriptURL: url => url
                                });
                            } catch (err) {
                                policy = window.trustedTypes.defaultPolicy;
                            }
                        }
                        if (policy && policy.createScriptURL) scriptUrl = policy.createScriptURL(scriptUrl);
                    } catch (e) {}

                    const tag = document.createElement('script');
                    tag.id = scriptId;
                    const nonceSource = document.querySelector('script[nonce]');
                    if (nonceSource && nonceSource.nonce) tag.nonce = nonceSource.nonce;
                    tag.src = scriptUrl;
                    tag.onload = () => resolve();
                    tag.onerror = () => reject(new Error('Không tải được enterprise.js'));
                    document.head.appendChild(tag);
                });
            }

            function executeOne(action) {
                return new Promise((resolve) => {
                    let settled = false;
                    const timer = setTimeout(() => {
                        if (!settled) {
                            settled = true;
                            resolve({ token: null, error: 'Timeout chờ grecaptcha.enterprise.execute' });
                        }
                    }, 15000);
                    try {
                        const runExecute = () => {
                            const fnToUse = window.__flow_real_execute || (
                                typeof grecaptcha !== 'undefined' && grecaptcha.enterprise && typeof grecaptcha.enterprise.execute === 'function'
                                    ? grecaptcha.enterprise.execute.bind(grecaptcha.enterprise)
                                    : null
                            );
                            if (!fnToUse) {
                                settled = true;
                                clearTimeout(timer);
                                resolve({ token: null, error: 'Không tìm thấy hàm grecaptcha execute' });
                                return;
                            }
                            Promise.resolve(fnToUse(SITE_KEY, { action }))
                                .then(token => {
                                    if (settled) return;
                                    settled = true;
                                    clearTimeout(timer);
                                    resolve({ token: typeof token === 'string' ? token : null, error: null });
                                })
                                .catch(error => {
                                    if (settled) return;
                                    settled = true;
                                    clearTimeout(timer);
                                    resolve({ token: null, error: errorText(error) });
                                });
                        };

                        if (typeof grecaptcha !== 'undefined' && grecaptcha.enterprise && grecaptcha.enterprise.ready) {
                            grecaptcha.enterprise.ready(runExecute);
                        } else {
                            runExecute();
                        }
                    } catch (error) {
                        settled = true;
                        clearTimeout(timer);
                        resolve({ token: null, error: errorText(error) });
                    }
                });
            }

            (async () => {
                try {
                    if (!hasEnterprise()) await loadEnterpriseScript(false);
                    let results = await Promise.all(ACTIONS.map(executeOne));

                    // Flow đôi khi đã nạp grecaptcha ở chế độ khác. Nếu toàn bộ
                    // execute thất bại, nạp lại rõ ràng với site key của Flow rồi thử một lần.
                    if (results.every(item => !item.token)) {
                        await loadEnterpriseScript(true);
                        results = await Promise.all(ACTIONS.map(executeOne));
                    }
                    finish({
                        tokens: results.map(item => item.token),
                        errors: results.map(item => item.error)
                    });
                } catch (error) {
                    finish({ tokens: ACTIONS.map(() => null), errors: ACTIONS.map(() => errorText(error)) });
                }
            })();
        `;
        this.updateStatus('fetching', `Đang trích xuất ${actions.length} Captcha song song...`);
        const res = await this.driver.executeAsyncScript(script);
        const tokens = res && Array.isArray(res.tokens) ? res.tokens : [];
        const errors = res && Array.isArray(res.errors) ? res.errors.filter(Boolean) : [];
        if (errors.length > 0) {
            const detail = [...new Set(errors)].join(' | ').substring(0, 500);
            this.lastError = detail;
            if (process.env.AVX_CONSOLE_LOG !== '0') console.warn(`⚠️ reCAPTCHA: ${detail}`);
        }
        return actions.map((_, index) => tokens[index] || null);
    }

    async handleConsecutiveErrors() {
        console.warn(`⚠️ [Chrome #${this.workerIndex + 1}] Lỗi captcha -> Xóa tất cả lịch sử data (Ctrl+H All Time) & F5 tải lại trang ngay...`);
        await this.clearAndReload('captcha_error');
    }

    // Cập nhật Proxy Realtime tức thì cho Chrome mà KHÔNG CẦN tắt đi bật lại
    async setProxy(newProxy, options = {}) {
        this.currentProxy = newProxy;
        this.assignedProxy = newProxy;
        const tag = `[Chrome #${this.workerIndex + 1}]`;
        const proxyDesc = newProxy ? newProxy.chromeFlag : 'Trực tiếp (Không Proxy)';

        if (this.relay) {
            this.relay.setProxy(newProxy);
            console.log(`⚡ ${tag} Đã cập nhật proxy Realtime: ${proxyDesc} (Chrome tiếp tục chạy bình thường)`);
        } else {
            console.log(`⚠️ ${tag} Relay chưa chạy, đã ghi nhận proxy: ${proxyDesc}`);
        }

        this.updateStatus('ready', this.currentProxy ? `Chrome sẵn sàng [Proxy: ${this.currentProxy.chromeFlag}]` : 'Chrome đã sẵn sàng');

        // Làm mới tab hiện tại nếu được yêu cầu để kiểm tra hoặc áp dụng ngay IP mới
        if (options.refresh && this.driver && this.isReady) {
            try {
                console.log(`🔄 ${tag} Đang làm mới tab để nhận IP mới ngay lập tức...`);
                await this.driver.navigate().refresh();
            } catch (refErr) {
                console.warn(`⚠️ ${tag} Lỗi làm mới tab:`, refErr.message);
            }
        }
        return true;
    }

    async restartBrowser(reason = 'watchdog_stagnant') {
        return await this.clearAndReload(reason);
    }

    async close() {
        this._closed = true;
        this.isReady = false;
        this.sessionVersion = (this.sessionVersion || 0) + 1;
        for (const task of this._queue.splice(0)) task.resolve(null);
        const driver = this.driver;
        this.driver = null;
        if (this.relay) {
            try { await this.relay.close(); } catch (_) {}
            this.relay = null;
        }
        if (driver) {
            try {
                await driver.quit();
                console.log("🚪 Đã đóng trình duyệt Selenium");
            } catch (error) {
                console.error("❌ Lỗi khi đóng trình duyệt:", error.message);
            }
        }
    }

    sleep(ms) {
        return new Promise(resolve => setTimeout(resolve, ms));
    }
}

module.exports = SeleniumTokenFetcher;
