const utils = require('./utils');
const SeleniumTokenFetcher = require('./seleniumTokenFetcher');
const CaptchaBrowserPool = require('./captchaBrowserPool');
let initializing = null;
let restarting = null;

async function ensureBrowser(afterRestart = false) {
    if (restarting && !afterRestart) return restarting;
    if (initializing) return initializing;
    initializing = (async () => {
        const current = utils.getSeleniumFetcher();
        if (current?.ensureHealthy && await current.ensureHealthy()) return current;
        if (current?.driver && current.isReady) {
            try { await current.driver.getWindowHandle(); return current; } catch (_) { current.isReady = false; }
        }
        if (current) await current.close();

        utils.logDebug('🌐 [BrowserService] Khởi động Chrome giải Captcha (theo cấu hình chuẩn Profile đăng nhập)...');

        const createFetcher = (workerIndex) => {
            return new SeleniumTokenFetcher({ workerIndex });
        };

        const targetBrowsers = require('./appConcurrency').browserCount();
        const fetcher = new CaptchaBrowserPool({
            createFetcher,
            browserCount: targetBrowsers,
            getBrowserCount: () => require('./appConcurrency').browserCount(),
            getLoad: () => require('./appConcurrency').configuredThreads(require('./generationQueue').limits),
            log: utils.logDebug
        });
        utils.setSeleniumFetcher(fetcher);
        
        if (!await fetcher.initBrowser()) {
            const message = fetcher.lastError || 'Không khởi động được trình duyệt Chrome';
            utils.logDebug('[BrowserService] Lỗi khởi động Chrome: ' + message);
            throw new Error(message);
        }
        utils.logDebug('[BrowserService] Trình duyệt Chrome giải Captcha đã sẵn sàng');
        return fetcher;
    })();
    try { return await initializing; } finally { initializing = null; }
}
function restartAllBrowsers() {
    if (restarting) return restarting;
    restarting = (async () => {
        if (initializing) await initializing;
        require('./captchaGeneration').beginReset();
        const current = utils.getSeleniumFetcher();
        if (current) await current.close();
        utils.setSeleniumFetcher(null);
        const next = await ensureBrowser(true);
        const status = next.snapshot?.();
        if (status && status.ready < status.target) throw new Error(`Chỉ ${status.ready}/${status.target} Chrome khởi động lại thành công: ${next.lastError || 'kiểm tra kết nối proxy'}`);
        return next;
    })().finally(() => { restarting = null; });
    return restarting;
}
module.exports = { ensureBrowser, restartAllBrowsers };
