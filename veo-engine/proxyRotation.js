let pending = null;

// Only explicit operator actions call this module. Refusals/captcha errors do not.
function rotateManual({ workerIndex } = {}) {
    if (pending) throw Object.assign(new Error('Đang xoay proxy; đợi thao tác hiện tại hoàn tất'), { httpStatus: 409 });
    if (workerIndex !== undefined && (!Number.isInteger(workerIndex) || workerIndex < 0 || workerIndex > 9)) {
        throw Object.assign(new Error('workerIndex phải là số nguyên 0–9'), { httpStatus: 400 });
    }
    const manager = require('./proxyManager');
    const utils = require('./utils');
    const source = workerIndex === undefined ? manager.getCurrentProxy() : manager.getWorkerProxy(workerIndex);
    if (!source) throw Object.assign(new Error('Chưa có proxy để xoay'), { httpStatus: 400 });
    pending = (async () => {
        manager.setRotationState('starting', { reason: 'manual', sourceId: source.sourceId || null, error: null, errorCode: null, providerStatusCode: null, retryAt: null, previousIp: source.providerIp || null, currentIp: source.providerIp || null, workerIndex: workerIndex ?? null, startedAt: Date.now(), completedAt: null });
        manager.addLog(`Admin yêu cầu xoay proxy ${workerIndex === undefined ? 'chính' : 'Chrome #' + (workerIndex + 1)}`, 'info');
        const next = source.provider ? await manager.resolveProvider(source, true)
            : workerIndex === undefined ? manager.rotateProxy('manual_rotate') : manager.rotateWorkerProxy(workerIndex, 'manual_rotate');
        await manager.ensureProviders();
        require('./captchaGeneration').beginReset();
        manager.setRotationState('applying');
        utils.clearProxyAgentCache();
        const current = utils.getSeleniumFetcher();
        if (current?.updateProxiesRealtime) await current.updateProxiesRealtime({ refresh: false });
        else if (current?.setProxy) await current.setProxy(next, { refresh: false });
        manager.setRotationState('restarting-chrome');
        manager.addLog('Đã áp dụng proxy; đang tắt/mở lại toàn bộ Chrome captcha', 'info');
        const fetcher = await require('./browserService').restartAllBrowsers();
        manager.invalidatePublicIp();
        manager.setRotationState('ready', { completedAt: Date.now(), error: null });
        manager.addLog('Toàn bộ Chrome đã nạp proxy mới; captcha cũ đã vô hiệu hóa, yêu cầu tiếp theo lấy captcha mới', 'info');
        return { success: true, currentProxy: next.chromeFlag, restarted: true, status: manager.getStatus(),
            workers: manager.getWorkerStatusList(fetcher.snapshot?.().workers || []), logs: manager.getLogs() };
    })().catch(error => {
        const waiting = error.retryAt > Date.now();
        manager.setRotationState(waiting ? 'waiting-provider' : 'failed', {
            error: error.message, errorCode: error.code || null, providerStatusCode: error.providerStatusCode || null,
            retryAt: error.retryAt || null, completedAt: Date.now()
        });
        manager.addLog((waiting ? 'Chờ nhà cung cấp, giữ proxy hiện tại: ' : 'Xoay proxy thất bại, giữ proxy hiện tại: ') + error.message, waiting ? 'warn' : 'error');
        throw error;
    }).finally(() => { pending = null; });
    return pending;
}
module.exports = { rotateManual };
