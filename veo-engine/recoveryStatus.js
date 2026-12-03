const state = { unusualCount: 0, lastUnusualAt: null, watchdogRestarts: 0, lastWatchdogAt: null, failedRecoveryCycles: 0 };
let awaitingRecoveryResult = false;
function unusual() {
    state.unusualCount++; state.lastUnusualAt = Date.now();
    if (awaitingRecoveryResult) { state.failedRecoveryCycles++; awaitingRecoveryResult = false; }
}
function watchdog() { state.watchdogRestarts++; state.lastWatchdogAt = Date.now(); awaitingRecoveryResult = true; }
function succeeded() { state.failedRecoveryCycles = 0; awaitingRecoveryResult = false; }
function snapshot() { return { ...state, awaitingRecoveryResult, adminReviewRequired: state.failedRecoveryCycles >= 3, watchdogThresholdSeconds: 60, refusalAction: 'admin-review' }; }
module.exports = { unusual, watchdog, succeeded, snapshot };
