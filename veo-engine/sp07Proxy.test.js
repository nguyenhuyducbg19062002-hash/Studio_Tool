const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), os = require('os'), path = require('path'), vm = require('vm');
const provider = require('./sp07Proxy');
const token = 'sp07v1exampletesttoken';
const reply = ip => ({ data: { status: 'SUCCESS', statusCode: 200, proxy: '127.0.0.2:8080:user:pass', ip_real: ip, country: 'vn', time_seconds_to_die: '1440' } });

function managerHarness(t, http) {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'sp07-test-'));
    t.after(() => {
        assert.ok(path.resolve(dir).startsWith(path.resolve(os.tmpdir()) + path.sep));
        fs.rmSync(dir, { recursive: true, force: true });
    });
    function load() {
        const module = { exports: {} };
        vm.runInNewContext(fs.readFileSync('proxyManager.js', 'utf8'), { module, __dirname: dir, console: { log() {}, error() {} }, setTimeout() {},
            require: name => name === './sp07Proxy' ? { ...provider, requestProxy: (source, operation) => provider.requestProxy(source, operation, http) } : require(name)
        });
        return module.exports;
    }
    return { manager: load(), load, dir };
}

test('SP07 accepts provider tokens, uses fixed endpoints and sanitizes provider errors', async () => {
    const source = provider.tokenInfo(token);
    assert.equal(source.provider, 'mkvn-sp07');
    assert.equal(provider.tokenInfo('sp07:' + token).sourceId, source.sourceId);
    assert.equal(provider.tokenInfo('127.0.0.1:8080'), null);
    for (const operation of ['current', 'get_new']) {
        const result = await provider.requestProxy(source, operation, { get: async (url, options) => {
            assert.equal(url, 'https://proxy.mkvn.net/sp07api/' + operation);
            assert.equal(options.params.token, token);
            assert.equal(options.proxy, false);
            assert.equal(options.maxRedirects, 0);
            return reply('1.2.3.4');
        } });
        assert.equal(result.ip, '1.2.3.4');
        assert.ok(result.expiresAt > result.fetchedAt);
    }
    await assert.rejects(provider.requestProxy(source, 'current', { get: async () => { throw { message: token, config: { token }, code: 'ETIMEDOUT' }; } }), e => !JSON.stringify(e).includes(token) && e.code === 'SP07_NETWORK_ERROR');
    await assert.rejects(provider.requestProxy(source, 'get_new', { get: async () => ({ data: { status: 'FAIL', statusCode: 429, message: token } }) }), e => !e.message.includes(token) && e.code === 'SP07_PROVIDER_ERROR');
});

test('shared proxy state resolves SP07 once, survives reload and keeps configuration flags', async t => {
    const calls = [];
    const h = managerHarness(t, { get: async url => { calls.push(url); return reply('1.2.3.4'); } });
    h.manager.saveProxies(token + '\n127.0.0.3:8080', false, true);
    assert.equal(h.manager.getCurrentProxy().resolved, false);
    await Promise.all([h.manager.ensureProviders(), h.manager.ensureProviders()]);
    assert.equal(calls.length, 1);
    assert.ok(calls[0].endsWith('/current'));
    assert.equal(h.manager.getCurrentProxy().url, 'http://user:pass@127.0.0.2:8080');
    assert.equal(h.manager.getCurrentProxy().raw, token);
    const reloaded = h.load();
    assert.equal(reloaded.getStatus().useProxyForRequests, true);
    assert.equal(reloaded.getStatus().autoRotateOnError, false);
    assert.equal(reloaded.getCurrentProxy().providerIp, '1.2.3.4');
    await reloaded.ensureProviders();
    assert.equal(calls.length, 1);
    assert.ok(!JSON.stringify(reloaded.getStatus().providers).includes(token));
    assert.ok(!JSON.stringify(reloaded.getLogs()).includes(token));
});

test('SP07 retains redacted provider reasons for 406 in JSON and HTTP errors', async () => {
    const source = provider.tokenInfo(token);
    for (const throws of [false, true]) {
        const response = { status: throws ? 406 : 200, data: { status: 'ERROR', statusCode: 406,
            error: 'Lý do cụ thể từ nhà cung cấp: ' + token } };
        await assert.rejects(provider.requestProxy(source, 'get_new', { get: async () => {
            if (throws) throw { response, config: { token } };
            return response;
        } }), error => {
            assert.equal(error.code, 'SP07_PROVIDER_ERROR');
            assert.equal(error.providerStatusCode, 406);
            assert.match(error.message, /Lý do cụ thể từ nhà cung cấp/);
            assert.ok(!JSON.stringify(error).includes(token));
            assert.ok(!error.message.includes(token));
            assert.equal(error.retryAt, undefined, 'do not invent a wait time or token-expiry diagnosis');
            return true;
        });
    }
});

test('SP07 parses observed 405 cooldown and Retry-After without confusing proxy lifetime', async () => {
    for (const response of [
        { status: 200, data: { status: 'ERROR', statusCode: 405, error: 'Thời gian lấy proxy mới còn 36 giây', time_seconds_to_die: 1600 } },
        { status: 406, headers: { 'retry-after': '36' }, data: { status: 'ERROR', statusCode: 406, error: 'Vui lòng thử lại sau' } }
    ]) {
        await assert.rejects(provider.requestProxy(provider.tokenInfo(token), 'get_new', { get: async () => response }), error => {
            assert.equal(error.code, 'SP07_COOLDOWN');
            assert.equal(error.httpStatus, 429);
            assert.equal(error.retryAfterSeconds, 36);
            assert.ok(error.retryAt > Date.now());
            return true;
        });
    }
});

function rotationHarness(manager, events) {
    const module = { exports: {} };
    vm.runInNewContext(fs.readFileSync('proxyRotation.js', 'utf8'), { module,
        require: name => name === './proxyManager' ? manager : name === './utils' ? {
            clearProxyAgentCache() { events.push('clear-agents'); },
            getSeleniumFetcher: () => ({ updateProxiesRealtime: async () => { events.push('apply-relay'); } })
        } : name === './captchaGeneration' ? { beginReset() { events.push('invalidate-captcha'); } }
            : name === './browserService' ? { restartAllBrowsers: async () => { events.push('restart-all'); return {}; } } : require(name)
    });
    return module.exports;
}

test('406 during manual rotation reports the exact provider reason without replacing the active proxy', async t => {
    const h = managerHarness(t, { get: async url => url.endsWith('/current') ? reply('1.2.3.4')
        : { status: 200, data: { status: 'ERROR', statusCode: 406, error: 'Nhà cung cấp chưa cấp được proxy mới' } } });
    h.manager.saveProxies(token, false, true);
    await h.manager.ensureProviders();
    const before = h.manager.getCurrentProxy().url;
    const events = [];
    await assert.rejects(rotationHarness(h.manager, events).rotateManual(), e => e.providerStatusCode === 406 && /chưa cấp được proxy mới/.test(e.message));
    assert.equal(h.manager.getCurrentProxy().url, before);
    assert.equal(h.manager.getStatus().rotation.stage, 'failed');
    assert.equal(h.manager.getStatus().rotation.providerStatusCode, 406);
    assert.equal(h.manager.getStatus().rotation.sourceId, provider.tokenInfo(token).sourceId);
    assert.deepEqual(events, []);
    assert.equal(h.manager.getLogs().filter(l => l.type === 'error').length, 1);
});

test('failed manual rotation preserves proxy, logs once and persists cooldown across reload', async t => {
    const events = [];
    let failure = true, newRequests = 0;
    const h = managerHarness(t, { get: async url => {
        if (url.endsWith('/current')) return reply('1.2.3.4');
        newRequests++;
        return failure ? { status: 200, data: { status: 'ERROR', statusCode: 405, error: 'Thời gian lấy proxy mới còn 36 giây' } } : reply('5.6.7.8');
    } });
    h.manager.saveProxies(token, false, true);
    await h.manager.ensureProviders();
    const rotation = rotationHarness(h.manager, events);
    await assert.rejects(rotation.rotateManual(), e => e.code === 'SP07_COOLDOWN');
    assert.equal(newRequests, 1);
    assert.deepEqual(events, [], 'do not invalidate captcha or restart Chrome on provider refusal');
    assert.equal(h.manager.getCurrentProxy().providerIp, '1.2.3.4');
    const waiting = h.manager.getStatus();
    assert.equal(waiting.rotation.stage, 'waiting-provider');
    assert.equal(waiting.rotation.previousIp, '1.2.3.4');
    assert.ok(waiting.providers[0].retryAt > Date.now());
    assert.equal(h.manager.getLogs().filter(l => /36 giây/.test(l.message)).length, 1);
    const reloaded = h.load();
    await assert.rejects(rotationHarness(reloaded, events).rotateManual(), e => e.code === 'SP07_COOLDOWN');
    assert.equal(newRequests, 1, 'repeat clicks and reload cannot hit get_new before the deadline');
    // Advance the persisted deadline without sleeping or contacting the real provider.
    const stateFile = path.join(h.dir, 'data', 'proxy-state.json');
    const state = JSON.parse(fs.readFileSync(stateFile));
    for (const entry of Object.values(state.providerCooldowns)) entry.retryAt = Date.now() - 1;
    fs.writeFileSync(stateFile, JSON.stringify(state));
    failure = false;
    const final = h.load();
    await rotationHarness(final, events).rotateManual();
    assert.equal(newRequests, 2);
    assert.equal(final.getCurrentProxy().providerIp, '5.6.7.8');
    assert.equal(final.getStatus().rotation.stage, 'ready');
    assert.equal(final.getStatus().providers[0].retryAt, null);
    assert.deepEqual(events, ['invalidate-captcha', 'clear-agents', 'apply-relay', 'restart-all']);
});

test('manual new IP waits for a concurrent current lookup instead of reusing its old IP', async t => {
    let release;
    const gate = new Promise(resolve => { release = resolve; });
    const calls = [];
    const h = managerHarness(t, { get: async url => {
        calls.push(url.endsWith('/current') ? 'current' : 'get_new');
        if (url.endsWith('/current')) { await gate; return reply('1.2.3.4'); }
        return reply('5.6.7.8');
    } });
    h.manager.saveProxies(token, false, true);
    const current = h.manager.ensureProviders();
    const events = [];
    const rotate = rotationHarness(h.manager, events).rotateManual();
    release();
    await Promise.all([current, rotate]);
    assert.deepEqual(calls, ['current', 'get_new']);
    assert.equal(h.manager.getCurrentProxy().providerIp, '5.6.7.8');
    assert.equal(events.filter(e => e === 'restart-all').length, 1);
});

test('proxy rotation API returns HTTP 429, Retry-After and provider details to API clients', async () => {
    const source = fs.readFileSync('server.js', 'utf8');
    const route = source.slice(source.indexOf("app.post('/api/proxies/rotate'"), source.indexOf("app.post('/api/proxies/test'"));
    const error = Object.assign(new Error('SP07 (405): Thời gian lấy proxy mới còn 36 giây'), {
        code: 'SP07_COOLDOWN', httpStatus: 429, providerStatusCode: 405, retryAfterSeconds: 36, retryAt: Date.now() + 36000
    });
    let handler;
    vm.runInNewContext(route, { app: { post: (url, fn) => { handler = fn; } }, require: () => ({ rotateManual: async () => { throw error; } }) });
    const res = { headers: {}, set(k,v) { this.headers[k] = v; }, status(v) { this.statusCode = v; return this; }, json(v) { this.body = v; return this; } };
    await handler({ body: {} }, res);
    assert.equal(res.statusCode, 429);
    assert.equal(res.headers['Retry-After'], '36');
    assert.equal(res.body.code, 'SP07_COOLDOWN');
    assert.equal(res.body.providerStatusCode, 405);
    assert.equal(res.body.retryAt, error.retryAt);
    assert.equal(res.body.retryAfterSeconds, 36);
    assert.equal(res.body.success, false);
});

test('manual SP07 rotation updates relay before restarting all Chrome and reports errors truthfully', async t => {
    const events = [];
    let ip = '1.2.3.4';
    const h = managerHarness(t, { get: async url => { events.push(url.endsWith('/get_new') ? 'new-ip' : 'current'); return reply(ip); } });
    h.manager.saveProxies(token, false, true); await h.manager.ensureProviders();
    const module = { exports: {} };
    const browser = { snapshot: () => ({ workers: [] }) };
    vm.runInNewContext(fs.readFileSync('proxyRotation.js', 'utf8'), { module,
        require: name => name === './proxyManager' ? h.manager : name === './utils' ? {
            clearProxyAgentCache() { events.push('clear-agents'); },
            getSeleniumFetcher: () => ({ updateProxiesRealtime: async options => { assert.equal(options.refresh, false); assert.equal(h.manager.getCurrentProxy().providerIp, ip); events.push('apply-relay'); } })
        } : name === './browserService' ? { restartAllBrowsers: async () => { events.push('restart-all'); return browser; } } : require(name)
    });
    ip = '5.6.7.8'; events.length = 0;
    const operation = module.exports.rotateManual();
    assert.throws(() => module.exports.rotateManual(), e => e.httpStatus === 409);
    const result = await operation;
    assert.equal(result.success, true);
    assert.deepEqual(events, ['new-ip', 'clear-agents', 'apply-relay', 'restart-all']);
    assert.equal(result.status.rotation.previousIp, '1.2.3.4');
    assert.equal(result.status.rotation.currentIp, ip);
    assert.equal(result.status.rotation.stage, 'ready');
    events.length = 0;
    await assert.rejects(module.exports.rotateManual(), e => e.code === 'SP07_IP_UNCHANGED');
    assert.deepEqual(events, ['new-ip']);
    assert.equal(h.manager.getStatus().rotation.stage, 'failed');
    assert.equal(h.manager.getCurrentProxy().providerIp, ip);
    assert.throws(() => module.exports.rotateManual({ workerIndex: 0.5 }), e => e.httpStatus === 400);
});

test('recovery telemetry counts refusals and watchdog restarts without calling the provider', () => {
    const module = { exports: {} };
    vm.runInNewContext(fs.readFileSync('recoveryStatus.js', 'utf8'), { module, Date });
    for (let i = 0; i < 3; i++) { module.exports.watchdog(); module.exports.unusual(); module.exports.unusual(); }
    assert.equal(module.exports.snapshot().unusualCount, 6);
    assert.equal(module.exports.snapshot().watchdogRestarts, 3);
    assert.equal(module.exports.snapshot().refusalAction, 'admin-review');
    assert.equal(module.exports.snapshot().failedRecoveryCycles, 3);
    assert.equal(module.exports.snapshot().adminReviewRequired, true);
    module.exports.succeeded();
    assert.equal(module.exports.snapshot().failedRecoveryCycles, 0);
    assert.equal(module.exports.snapshot().adminReviewRequired, false);
    assert.ok(!require('./adminDebug').redact('token ' + token).includes(token));
});

test('explicit browser replacement invalidates captcha and replaces the whole pool once', async () => {
    let fetcher, starts = 0, closes = 0, invalidations = 0;
    class Fetcher {
        async initBrowser() { starts++; this.isReady = true; this.driver = { getWindowHandle: async () => {} }; return true; }
        async close() { closes++; this.isReady = false; this.driver = null; }
    }
    const module = { exports: {} };
    vm.runInNewContext(fs.readFileSync('browserService.js', 'utf8'), { module,
        require: name => name === './utils' ? { getSeleniumFetcher: () => fetcher, setSeleniumFetcher: v => { fetcher = v; }, logDebug() {} }
            : name === './seleniumTokenFetcher' ? Fetcher : name === './captchaBrowserPool' ? require('./captchaBrowserPool')
            : name === './appConcurrency' ? { configuredThreads: () => 5, browserCount: () => 2 }
            : name === './generationQueue' ? { limits: {} } : name === './captchaGeneration' ? { beginReset() { invalidations++; } } : require(name)
    });
    try {
        const first = await module.exports.ensureBrowser();
        const [second, same] = await Promise.all([module.exports.restartAllBrowsers(), module.exports.restartAllBrowsers()]);
        assert.notEqual(first, second); assert.equal(second, same);
        assert.equal(starts, 4); assert.equal(closes, 2); assert.equal(invalidations, 1);
        assert.equal(first.closed, true); assert.equal(second.isReady, true);
    } finally { await fetcher?.close(); }
});
