const fs = require('fs');
const path = require('path');
const control = require('./flowControl');
const diagnostics = require('./jobDiagnostics');
class GenerationQueue {
    constructor(file = path.join(require('./appPaths').WRITE_DIR, 'data', 'generation-limits.json')) {
        this.file = file;
        this.limits = { image: 120, video: 60, vids: 5 };
        this.maxPending = 5000;
        this.active = { image: 0, video: 0, vids: 0 };
        this.pending = { image: [], video: [], vids: [] };
        this.accountActive = { image: new Map(), video: new Map(), vids: new Map() };
        this.accountCursor = { image: new Map(), video: new Map(), vids: new Map() };
        this.perAccount = { image: 50, video: 20, vids: 5 };
        this.random = Math.random;
        this.drainScheduled = { image: false, video: false, vids: false };
        // Paused: jobs already running finish, queued jobs wait until resume().
        this.paused = false;
        this.lastLimitsMtime = 0;
        try {
            this.lastLimitsMtime = fs.statSync(file).mtimeMs;
            this.validate(JSON.parse(fs.readFileSync(file, 'utf8')));
        } catch (e) { if (e.code !== 'ENOENT') throw e; }
        this.reloadTimer = setInterval(() => {
            try {
                const mtime = fs.statSync(this.file).mtimeMs;
                if (mtime !== this.lastLimitsMtime) {
                    this.lastLimitsMtime = mtime;
                    this.validate(JSON.parse(fs.readFileSync(this.file, 'utf8')));
                    for (const kind of ['image', 'video', 'vids']) this.drain(kind);
                }
            } catch (_) {}
        }, 1000);
        this.reloadTimer.unref();
    }
    validate(values) {
        const vids = values.vids ?? this.limits.vids;
        const perVids = values.perAccount?.vids ?? this.perAccount.vids;
        if (![vids, perVids].every(v => Number.isInteger(v) && v >= 1 && v <= 1000)) throw new Error('Luồng Vids và perAccount.vids phải từ 1 đến 1000');
        for (const kind of ['image', 'video']) if (!Number.isInteger(values[kind]) || values[kind] < 1 || values[kind] > 1000) throw new Error('Số luồng ảnh/video phải là số nguyên từ 1 đến 1000');
        if (values.perAccount !== undefined) {
            for (const kind of ['image', 'video']) if (!Number.isInteger(values.perAccount[kind]) || values.perAccount[kind] < 1 || values.perAccount[kind] > 1000) throw new Error('perAccount.image/video phải từ 1 đến 1000');
            this.perAccount = { ...values.perAccount, vids: perVids };
        } else {
            this.perAccount = {
                ...this.perAccount
            };
        }
        this.limits = { image: values.image, video: values.video, vids };
    }
    save(values) {
        const old = this.limits, oldPerAccount = this.perAccount;
        this.validate(values);
        try {
            fs.mkdirSync(path.dirname(this.file), { recursive: true });
            fs.writeFileSync(this.file + '.tmp', JSON.stringify({ ...this.limits, perAccount: this.perAccount }, null, 2));
            fs.renameSync(this.file + '.tmp', this.file);
            try { this.lastLimitsMtime = fs.statSync(this.file).mtimeMs; } catch (_) {}
        } catch (e) { this.limits = old; this.perAccount = oldPerAccount; throw e; }
        for (const kind of ['image', 'video', 'vids']) this.drain(kind);
        return this.snapshot();
    }
    snapshot() { return { limits: { ...this.limits }, perAccount: { ...this.perAccount }, activeByAccount: Object.fromEntries(['image', 'video', 'vids'].map(k => [k, Object.fromEntries(this.accountActive[k])])), active: { ...this.active }, paused: this.paused, queued: Object.fromEntries(['image', 'video', 'vids'].map(k => [k, this.pending[k].length])) }; }
    run(kind, execute, onStart = () => {}, options = {}) {
        control.assertRunning();
        if (!this.pending[kind]) return Promise.reject(new Error('INVALID_GENERATION_KIND'));
        if (this.pending[kind].length >= this.maxPending) return Promise.reject(new Error('GENERATION_QUEUE_FULL'));
        if (options.accounts && (!Array.isArray(options.accounts) || !options.accounts.length || options.accounts.some(a => typeof a !== 'string' || !a))) return Promise.reject(new Error('INVALID_GENERATION_ACCOUNTS'));
        const epoch = control.getEpoch();
        const diagnosticId = diagnostics.create(kind, options);
        return new Promise((resolve, reject) => {
            const receivedAtMs = Number.isSafeInteger(options.receivedAtMs) ? options.receivedAtMs : Date.now();
            const accountsKey = options.accounts ? JSON.stringify(options.accounts) : '';
            const task = { execute, onStart, resolve, reject, epoch, diagnosticId, accounts: options.accounts, accountsKey, receivedAtMs, tieBreaker: this.random() };
            const q = this.pending[kind];
            const len = q.length;
            if (len === 0 || receivedAtMs >= q[len - 1].receivedAtMs) {
                q.push(task);
            } else {
                q.push(task);
                q.sort((a, b) => a.receivedAtMs - b.receivedAtMs || a.tieBreaker - b.tieBreaker);
            }
            if (!this.drainScheduled[kind]) {
                this.drainScheduled[kind] = true;
                setImmediate(() => { this.drainScheduled[kind] = false; this.drain(kind); });
            }
        });
    }
    pause() { this.paused = true; return this.snapshot(); }
    resume() { this.paused = false; for (const kind of ['image', 'video', 'vids']) this.drain(kind); return this.snapshot(); }
    drain(kind) {
        if (this.paused) return;
        while (this.active[kind] < this.limits[kind] && this.pending[kind].length) {
            let index = -1, account;
            for (let i = 0; i < this.pending[kind].length; i++) {
                const candidate = this.pending[kind][i];
                if (candidate.epoch !== control.getEpoch() || !candidate.accounts) { index = i; break; }
                const names = candidate.accounts, key = candidate.accountsKey || JSON.stringify(names);
                const cursor = this.accountCursor[kind].get(key) || 0;
                for (let offset = 0; offset < names.length; offset++) {
                    const position = (cursor + offset) % names.length, name = names[position];
                    if ((this.accountActive[kind].get(name) || 0) < this.perAccount[kind]) {
                        if (this.accountCursor[kind].size >= 1000 && !this.accountCursor[kind].has(key)) this.accountCursor[kind].delete(this.accountCursor[kind].keys().next().value);
                        index = i; account = name; this.accountCursor[kind].set(key, (position + 1) % names.length); break;
                    }
                }
                if (index !== -1) break;
            }
            if (index === -1) break;
            const task = this.pending[kind].splice(index, 1)[0];
            if (task.epoch !== control.getEpoch()) { const error = new Error('STOPPED_BY_USER'); diagnostics.finish(task.diagnosticId, null, error); task.reject(error); continue; }
            this.active[kind]++;
            if (account) this.accountActive[kind].set(account, (this.accountActive[kind].get(account) || 0) + 1);
            diagnostics.start(task.diagnosticId, account);
            Promise.resolve().then(() => diagnostics.run(task.diagnosticId, () => control.run(async () => { control.assertRunning(); task.onStart(account); return control.wait(() => task.execute(account)); })))
                .then(result => { diagnostics.finish(task.diagnosticId, result, task.epoch !== control.getEpoch() ? new Error('STOPPED_BY_USER') : null); task.resolve(result); }, error => {
                    diagnostics.finish(task.diagnosticId, null, error);
                    require('./adminDebug').record(`[QUEUE][${kind}][${account || 'auto'}] ${error.message || error}`, error.message === 'STOPPED_BY_USER' ? 'info' : 'error');
                    task.reject(error);
                }).finally(() => {
                    this.active[kind]--;
                    if (account) { const remaining = this.accountActive[kind].get(account) - 1; if (remaining) this.accountActive[kind].set(account, remaining); else this.accountActive[kind].delete(account); }
                    if (!this.drainScheduled[kind]) {
                        this.drainScheduled[kind] = true;
                        setImmediate(() => { this.drainScheduled[kind] = false; this.drain(kind); });
                    }
                });
        }
    }
    cancel() { this.paused = false; for (const kind of ['image', 'video', 'vids']) for (const task of this.pending[kind].splice(0)) { const error = new Error('STOPPED_BY_USER'); diagnostics.finish(task.diagnosticId, null, error); task.reject(error); } }
}
const queue = new GenerationQueue();
module.exports = queue;
module.exports.GenerationQueue = GenerationQueue;
