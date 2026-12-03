// A shared queue keeps work movable while extra Chrome workers are starting.
class CaptchaBrowserPool {
    constructor({ createFetcher, getLoad, browserCount = 0, getBrowserCount = () => require('./appConcurrency').browserCount(), log = () => {}, now = Date.now }) {
        this.createFetcher = createFetcher; this.getLoad = getLoad; this.log = log; this.now = now;
        this.browserCount = browserCount;
        this.getBrowserCount = getBrowserCount;
        this.workers = []; this._queue = []; this.target = browserCount || 1; this.closed = false;
        this.initializing = null; this.retryAt = 0; this._resetPromise = null;
        this.stats = { succeeded: 0, failed: 0, cancelled: 0, waitMs: 0, fetchMs: 0, samples: 0, recent: [] };
    }
    get driver() { return this.workers.find(w => w.fetcher.isReady)?.fetcher.driver || null; }
    get isReady() { return !this.closed && this.workers.some(w => w.fetcher.isReady && !w.fetcher._resetting); }
    get lastError() { return this.workers.map(w => w.fetcher.lastError).filter(Boolean).join(' | ') || null; }
    get _resetting() { return !!this._resetPromise; }
    get _pumping() { return this.workers.some(w => w.active > 0); }
    snapshot() {
        return { target: this.target, ready: this.workers.filter(w => w.fetcher.isReady).length, queued: this._queue.length, stats: { ...this.stats, recent: this.stats.recent.slice(-50) },
            workers: this.workers.map((w, i) => ({
                id: i + 1,
                ready: !!w.fetcher.isReady,
                active: w.active,
                resetting: !!w.fetcher._resetting,
                proxy: w.fetcher.currentProxy ? w.fetcher.currentProxy.chromeFlag : (require('./proxyManager').getWorkerProxy(i)?.chromeFlag || 'Trực tiếp (Không Proxy)'),
                consecutiveErrors: w.fetcher.consecutiveErrors || 0,
                resetCount: w.fetcher.resetCount || 0,
                lastError: w.fetcher.lastError || null
            })) };
    }
    async initBrowser() {
        this.closed = false;
        await this.ensureCapacity(true);
        if (!this.timer) { this.timer = setInterval(() => { this.ensureCapacity().catch(e => this.log('[CAPTCHA POOL] ' + e.message)); }, 1000); this.timer.unref(); }
        return this.isReady;
    }
    async ensureHealthy() {
        await Promise.all(this.workers.map(async w => {
            if (!w.fetcher.isReady || w.fetcher._resetPromise) return;
            try { await w.fetcher.driver.getWindowHandle(); }
            catch (e) { w.fetcher.isReady = false; w.fetcher.lastError = e.message; }
        }));
        await this.ensureCapacity(true);
        return this.isReady;
    }
    async setTarget(newTarget) {
        if (!Number.isInteger(newTarget) || newTarget < 1) return;
        this.target = newTarget;
        this.browserCount = newTarget;
        // Đóng các worker thừa nếu người dùng giảm số lượng Chrome ở app
        while (this.workers.length > this.target) {
            const excess = this.workers.pop();
            if (excess && excess.fetcher) {
                try { await excess.fetcher.close(); } catch (_) {}
            }
        }
        await this.ensureCapacity(true);
        this.pump();
    }
    ensureCapacity(force = false) {
        if (this.closed) return Promise.resolve();
        const configuredCount = this.browserCount > 0 ? this.browserCount : this.getBrowserCount();
        
        // Người dùng cài đặt ở app bao nhiêu Chrome thì API áp dụng chính xác bấy nhiêu
        if (configuredCount > 0) {
            this.target = configuredCount;
            while (this.workers.length > this.target) {
                const excess = this.workers.pop();
                if (excess && excess.fetcher) {
                    excess.fetcher.close().catch(() => {});
                }
            }
        } else {
            let autoCount = 1;
            if (this.getLoad() > 60) autoCount = 3;
            if (autoCount > this.target) this.target = autoCount;
        }

        if (this.initializing) return this.initializing;
        if (!force && this.now() < this.retryAt) return Promise.resolve();
        this.initializing = (async () => {
            while (!this.closed && this.workers.length < this.target) {
                const idx = this.workers.length;
                this.workers.push({ fetcher: this.createFetcher(idx), active: 0 });
            }
            for (let i = 0; i < this.workers.length; i++) {
                const w = this.workers[i];
                if (w.fetcher.isReady || w.fetcher._resetPromise || this.closed) continue;
                try {
                    if (w.fetcher.driver) await w.fetcher.close();
                    if (this.closed) return;
                    w.fetcher.poolManaged = true;
                    if (!await w.fetcher.initBrowser()) throw new Error(w.fetcher.lastError || 'Không mở được Chrome');
                    this.log(`[CAPTCHA POOL] Chrome #${i + 1} sẵn sàng`);
                } catch (e) {
                    w.fetcher.isReady = false;
                    w.fetcher.lastError = e.message;
                    this.retryAt = this.now() + 5000;
                    this.log(`[CAPTCHA POOL] Chrome #${i + 1} lỗi: ${e.message}`);
                }
                this.pump();
            }
        })().finally(() => { this.initializing = null; this.pump(); });
        return this.initializing;
    }
    getCaptchaToken(action = 'IMAGE_GENERATION') {
        if (this.closed) return Promise.resolve(null);
        const control = require('./flowControl');
        let task;
        return control.wait(() => {
            this.ensureCapacity().catch(e => this.log('[CAPTCHA POOL] ' + e.message));
            return new Promise(resolve => {
                task = { action, resolve, epoch: control.getEpoch(), retries: 0, queuedAt: this.now(), jobId: require('./jobDiagnostics').current() };
                this._queue.push(task); this.pump();
            });
        }, () => {
            const index = this._queue.indexOf(task);
            if (index >= 0) this._queue.splice(index, 1);
            task?.resolve(null);
        }).catch(error => { if (error.message === 'STOPPED_BY_USER') return null; throw error; });
    }
    pump() {
        if (this.closed || this._resetPromise) return;
        const control = require('./flowControl');
        const configuredBatch = Number(process.env.FLOW_CAPTCHA_BATCH_SIZE || 4);
        const maxActivePerWorker = Number.isInteger(configuredBatch) && configuredBatch >= 1 && configuredBatch <= 25 ? configuredBatch : 4;
        for (const w of this.workers) {
            while (this._queue.length && w.active < maxActivePerWorker && w.fetcher.isReady && !w.fetcher._resetting) {
                const task = this._queue.shift(), version = w.fetcher.sessionVersion || 0;
                if (task.epoch !== control.getEpoch()) { task.resolve(null); continue; }
                const started = this.now(), waitMs = started - task.queuedAt;
                const measure = (token, error) => {
                    const cancelled = task.epoch !== control.getEpoch() || this.closed;
                    const sessionChanged = version !== (w.fetcher.sessionVersion || 0);
                    const sample = { at: this.now(), worker: this.workers.indexOf(w) + 1, waitMs, fetchMs: this.now() - started, success: !cancelled && !sessionChanged && !!token && token.length > 50, hasToken: !!token && token.length > 50, cancelled, sessionChanged };
                    this.stats[cancelled ? 'cancelled' : sample.success ? 'succeeded' : 'failed']++; this.stats.samples++; this.stats.waitMs += waitMs; this.stats.fetchMs += sample.fetchMs;
                    this.stats.recent.push(sample); if (this.stats.recent.length > 200) this.stats.recent.shift();
                    const detail = error?.message || (!sample.hasToken ? w.fetcher.lastError : null);
                    require('./jobDiagnostics').noteFor(task.jobId, 'captcha-browser', { ...sample, error: detail ? require('./adminDebug').redact(detail) : null });
                };
                w.active++;
                Promise.resolve().then(() => w.fetcher.getCaptchaToken(task.action)).then(token => {
                    measure(token);
                    if (task.epoch !== control.getEpoch() || this.closed) return task.resolve(null);
                    if (version !== (w.fetcher.sessionVersion || 0) && task.retries++ < 3) { task.queuedAt = this.now(); this._queue.push(task); }
                    else task.resolve(token);
                }, e => { measure(null, e); this.log('[CAPTCHA POOL] ' + e.message); task.resolve(null); }).finally(() => { w.active--; this.pump(); });
            }
        }
        // Never leave callers hanging if all browser startups failed.
        if (!this.isReady && !this.initializing && !this.workers.some(w => w.fetcher._resetPromise)) for (const task of this._queue.splice(0)) task.resolve(null);
    }
    clearAndReload(reason = 'manual') {
        if (this._resetPromise) return this._resetPromise;
        require('./captchaGeneration').beginReset();
        this._resetPromise = (async () => {
            if (this.initializing) await this.initializing;
            const results = await Promise.allSettled(this.workers.map(w => w.fetcher.clearAndReload(reason)));
            for (const r of results) if (r.status === 'rejected') this.log('[CAPTCHA POOL] Reset lỗi: ' + r.reason.message);
            return this.isReady;
        })().finally(() => { this._resetPromise = null; this.pump(); });
        return this._resetPromise;
    }
    restartPool(reason = 'watchdog_stagnant') {
        return this.clearAndReload(reason);
    }
    restartBrowser(reason = 'watchdog_stagnant') {
        return this.clearAndReload(reason);
    }
    // Cập nhật Proxy Realtime tức thì cho toàn bộ các Chrome worker đang chạy mà không cần tắt đi bật lại
    async updateProxiesRealtime(options = {}) {
        const proxyManager = require('./proxyManager');
        const results = [];
        for (let i = 0; i < this.workers.length; i++) {
            const w = this.workers[i];
            const p = proxyManager.getWorkerProxy(i);
            if (w.fetcher && typeof w.fetcher.setProxy === 'function') {
                const r = await w.fetcher.setProxy(p, options);
                results.push(r);
            }
        }
        return results;
    }

    // Cập nhật Proxy Realtime tức thì cho 1 Chrome worker cụ thể
    async setWorkerProxy(workerIndex, proxyInfo, options = {}) {
        const w = this.workers[workerIndex];
        if (w && w.fetcher && typeof w.fetcher.setProxy === 'function') {
            return await w.fetcher.setProxy(proxyInfo, options);
        }
        return false;
    }

    // Lấy IP công cộng thực tế của Chrome Captcha Worker
    async getBrowserPublicIp() {
        const readyWorker = this.workers.find(w => w.fetcher && w.fetcher.isReady && !w.fetcher._resetting) || this.workers[0];
        if (readyWorker && readyWorker.fetcher && typeof readyWorker.fetcher.getBrowserPublicIp === 'function') {
            return await readyWorker.fetcher.getBrowserPublicIp();
        }
        return null;
    }

    async close() {
        this.closed = true; clearInterval(this.timer); this.timer = null;
        for (const task of this._queue.splice(0)) task.resolve(null);
        if (this.initializing) await this.initializing;
        if (this._resetPromise) await this._resetPromise;
        await Promise.allSettled(this.workers.map(w => w.fetcher.close()));
    }
}
module.exports = CaptchaBrowserPool;
