// Spacing between generation requests of one account. Images and videos have their own lane
// (1.3.6: image 300 ms, video 1 s; was 2 s shared, which capped an account at ~8 images in
// flight whatever the thread setting). A refusal still pauses the whole account (cooldown).
const DEFAULT_INTERVALS = Object.freeze({ image: 300, video: 1000 });
class AccountRpcGate {
    constructor({ now = Date.now, sleep = ms => require('./flowControl').sleep(ms), intervalMs, intervals } = {}) {
        this.now = now; this.sleep = sleep; this.accounts = new Map();
        this.intervals = intervals || (Number.isInteger(intervalMs) ? { image: intervalMs, video: intervalMs } : { ...DEFAULT_INTERVALS });
    }
    get intervalMs() { return this.intervals.video; }
    state(account) {
        if (!this.accounts.has(account)) this.accounts.set(account, { lanes: {}, cooldownUntil: 0, failures: 0, generation: undefined });
        return this.accounts.get(account);
    }
    beforeSend(account, kind = 'video') {
        const state = this.state(account), lane = kind === 'image' ? 'image' : 'video';
        const l = state.lanes[lane] ||= { tail: Promise.resolve(), nextAt: 0 };
        const admitted = l.tail.then(async () => {
            require('./flowControl').assertRunning();
            for (;;) {
                const wait = Math.max(l.nextAt, state.cooldownUntil) - this.now();
                if (wait <= 0) break;
                await this.sleep(wait);
            }
            l.nextAt = this.now() + this.intervals[lane];
        });
        l.tail = admitted.catch(() => {});
        return admitted;
    }
    async waitForCooldown(account) {
        require('./flowControl').assertRunning();
        const state = this.state(account);
        while (state.cooldownUntil > this.now()) await this.sleep(state.cooldownUntil - this.now());
        require('./flowControl').assertRunning();
    }
    succeeded(account) {
        const state = this.state(account);
        if (state.cooldownUntil <= this.now()) { state.failures = 0; state.generation = undefined; }
    }
    refused(account, generation) {
        const state = this.state(account);
        if (state.cooldownUntil > this.now()) return state.cooldownUntil - this.now();
        state.generation = generation;
        state.failures = Math.min(state.failures + 1, 4);
        const delay = Math.min(60000, 10000 * 2 ** (state.failures - 1));
        state.cooldownUntil = Math.max(state.cooldownUntil, this.now() + delay);
        return delay;
    }
}
const configured = Number(process.env.FLOW_RPC_INTERVAL_MS);
const gate = new AccountRpcGate(Number.isInteger(configured) && configured >= 0 && configured <= 60000 ? { intervalMs: configured } : {});
module.exports = gate;
module.exports.AccountRpcGate = AccountRpcGate;
