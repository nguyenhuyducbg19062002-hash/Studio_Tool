// Live progress of one generation job, for screens that show "what is it doing right now".
// runGenerationJob runs a job inside run(listener, fn); code deep in the Flow calls (upload,
// submit, captcha, render polling) calls report(stage, info) without knowing who listens.
// Reports outside a listened job are ignored. A listener error never breaks the job.
const { AsyncLocalStorage } = require('async_hooks');
const store = new AsyncLocalStorage();

function run(listener, fn) { return typeof listener === 'function' ? store.run(listener, fn) : fn(); }
function report(stage, info) {
    const listener = store.getStore();
    if (!listener) return;
    try { listener(stage, info || {}); } catch (_) {}
}

module.exports = { run, report };
