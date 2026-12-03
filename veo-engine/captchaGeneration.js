const { AsyncLocalStorage } = require('async_hooks');
const attempts = new AsyncLocalStorage();
let generation = 0;
function current() { return generation; }
function beginReset() { return ++generation; }
function tokenIssued(epoch) { const attempt = attempts.getStore(); if (attempt) { attempt.generation = epoch; attempt.issuedAt = Date.now(); } }
function tokenState() { const attempt = attempts.getStore(); return attempt ? { ...attempt } : null; }
function runAttempt(execute) {
    const attempt = { generation };
    return attempts.run(attempt, async () => {
        try { return await execute(); }
        catch (error) { if (error && typeof error === 'object' && error.captchaGeneration === undefined) error.captchaGeneration = attempt.generation; throw error; }
    });
}
module.exports = { current, beginReset, tokenIssued, tokenState, runAttempt };
