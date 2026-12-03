const { AsyncLocalStorage } = require('async_hooks');
const { setMaxListeners } = require('events');
const scope = new AsyncLocalStorage();
function newController() {
    const value = new AbortController();
    setMaxListeners(0, value.signal); // Jobs remove their listeners when they settle.
    return value;
}
let stopped = false, epoch = 0, controller = newController();
function assertRunning() {
    if (stopped || (scope.getStore() !== undefined && scope.getStore() !== epoch)) throw new Error('STOPPED_BY_USER');
}
function stop() { stopped = true; epoch++; controller.abort(); }
function reset() { if (stopped) { stopped = false; controller = newController(); } }
function run(fn) { assertRunning(); return scope.getStore() === undefined ? scope.run(epoch, fn) : fn(); }
function wait(execute, onCancel = () => {}) {
    assertRunning();
    const signal = controller.signal, startedEpoch = epoch;
    return new Promise((resolve, reject) => {
        let settled = false;
        const finish = (error, result) => {
            if (settled) return;
            settled = true;
            signal.removeEventListener('abort', cancel);
            if (error) reject(error); else resolve(result);
        };
        const cancel = () => {
            try { onCancel(); } catch (_) {}
            finish(new Error('STOPPED_BY_USER'));
        };
        signal.addEventListener('abort', cancel, { once: true });
        Promise.resolve().then(() => {
            if (signal.aborted || startedEpoch !== epoch) throw new Error('STOPPED_BY_USER');
            return execute();
        }).then(result => {
            if (signal.aborted || startedEpoch !== epoch) finish(new Error('STOPPED_BY_USER'));
            else finish(null, result);
        }, error => finish(signal.aborted || startedEpoch !== epoch ? new Error('STOPPED_BY_USER') : error));
    });
}
function sleep(ms) {
    assertRunning();
    const signal = controller.signal;
    return new Promise((resolve, reject) => {
        const cancel = () => { clearTimeout(timer); signal.removeEventListener('abort', cancel); reject(new Error('STOPPED_BY_USER')); };
        const timer = setTimeout(() => { signal.removeEventListener('abort', cancel); resolve(); }, ms);
        signal.addEventListener('abort', cancel, { once: true });
    });
}
function install(axios) {
    axios.interceptors.request.use(config => {
        if (scope.getStore() !== undefined && /^(?:https:\/\/(?:flow\.google\.com|flow-content\.google|labs\.google|docs\.google\.com|appsgenaiserver-pa\.clients6\.google\.com|[^/]*googleusercontent\.com|[^/]*googleapis\.com)(?:\/|$)|http:\/\/(?:localhost|127\.0\.0\.1):3001\/(?:get-token|reset)(?:[/?]|$))/i.test(config.url || '')) {
            assertRunning(); config.signal = controller.signal;
        }
        return config;
    });
}
module.exports = { assertRunning, stop, reset, run, wait, sleep, install, getEpoch: () => epoch };
