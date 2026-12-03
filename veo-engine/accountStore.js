const fs = require('fs');
const path = require('path');
const clone = value => JSON.parse(JSON.stringify(value));
const equal = (a, b) => JSON.stringify(a) === JSON.stringify(b);
// Chỉ ghi các field thay đổi so với snapshot đã đọc, giữ thay đổi của tiến trình khác.
function merge(base, local, disk) {
    const result = clone(disk);
    for (const name of new Set([...Object.keys(base), ...Object.keys(local)])) {
        if (!(name in local)) { if (name in base) delete result[name]; continue; }
        if (!(name in base)) { result[name] = { ...(result[name] || {}), ...local[name] }; continue; }
        if (!(name in disk)) continue; // Không hồi sinh profile đã bị tiến trình khác xóa.
        for (const field of new Set([...Object.keys(base[name]), ...Object.keys(local[name])])) {
            if (equal(base[name][field], local[name][field])) continue;
            if (!result[name]) result[name] = {};
            if (!(field in local[name])) delete result[name][field];
            else result[name][field] = clone(local[name][field]);
        }
        if (Array.isArray(result[name]?.projects) && result[name].projects.length > 20) {
            result[name].projects = result[name].projects.slice(-20);
        }
    }
    return result;
}
class AccountStore {
    constructor(file, onChange = () => {}, onError = () => {}) {
        this.file = file; this.lock = file + '.lock'; this.cache = null;
        this.base = {}; this.signature = ''; this.timer = null; this.pending = false;
        this.onChange = onChange; this.onError = onError;
        this._lastStampTime = 0; this._cachedStamp = '';
        this.revision = 0; this.flushing = null;
    }
    stamp(force = false) {
        const now = Date.now();
        if (!force && this._lastStampTime && (now - this._lastStampTime < 60) && this._cachedStamp !== undefined) {
            return this._cachedStamp;
        }
        try {
            const s = fs.statSync(this.file);
            this._cachedStamp = `${s.mtimeMs}:${s.size}:${s.ino}`;
            this._lastStampTime = now;
            return this._cachedStamp;
        } catch (e) {
            if (e.code === 'ENOENT') {
                this._cachedStamp = '';
                this._lastStampTime = now;
                return '';
            }
            throw e;
        }
    }
    read() { return fs.existsSync(this.file) ? JSON.parse(fs.readFileSync(this.file, 'utf8')) : {}; }
    get() {
        if (this.flushing && this.cache) return this.cache;
        try {
            const signature = this.stamp();
            if (this.cache && signature === this.signature) return this.cache;
            const disk = this.read(), previous = this.base;
            const next = this.cache ? merge(this.base, this.cache, disk) : disk;
            // Giữ identity object: code đang giữ reference account vẫn cập nhật được.
            if (!this.cache) this.cache = next;
            else {
                for (const name of Object.keys(this.cache)) if (!(name in next)) delete this.cache[name];
                for (const [name, value] of Object.entries(next)) {
                    if (!this.cache[name]) this.cache[name] = value;
                    else { for (const f of Object.keys(this.cache[name])) if (!(f in value)) delete this.cache[name][f]; Object.assign(this.cache[name], value); }
                }
            }
            this.base = clone(disk); this.signature = signature;
            this.onChange(previous, disk, true);
        } catch (error) { this.onError(error); }
        return this.cache || {};
    }
    acquire() {
        try {
            const fd = fs.openSync(this.lock, 'wx');
            fs.writeFileSync(fd, String(process.pid)); return fd;
        } catch (error) {
            if (error.code !== 'EEXIST') throw error;
            // Khôi phục lock của tiến trình đã chết; không giành lock còn sống.
            try {
                const pid = Number(fs.readFileSync(this.lock, 'utf8'));
                if (pid > 0) {
                    try { process.kill(pid, 0); }
                    catch (e) { if (e.code === 'ESRCH') fs.unlinkSync(this.lock); }
                } else if (Date.now() - fs.statSync(this.lock).mtimeMs > 10000) fs.unlinkSync(this.lock);
            } catch (_) {}
            return null;
        }
    }
    schedule(ms = 50) {
        if (!this.timer) this.timer = setTimeout(() => { this.timer = null; this.flushAsync().catch(this.onError); }, ms);
    }
    save(data, sync = false) {
        this.cache = data; this.pending = true; this.revision++;
        if (sync) { if (this.timer) clearTimeout(this.timer); this.timer = null; this.flush(); }
        else this.schedule(100);
    }
    flushAsync() {
        if (this.flushing) return this.flushing;
        if (!this.pending) return Promise.resolve();
        const base = clone(this.base), local = clone(this.cache || {}), revision = this.revision;
        this.flushing = (async () => {
            let lock, temp;
            try {
                await fs.promises.mkdir(path.dirname(this.file), { recursive: true });
                try {
                    lock = await fs.promises.open(this.lock, 'wx');
                    await lock.writeFile(String(process.pid));
                } catch (error) {
                    if (error.code !== 'EEXIST') throw error;
                    // Reuse stale-lock recovery; never take a live writer's lock.
                    const fd = this.acquire();
                    if (fd !== null) { fs.closeSync(fd); fs.unlinkSync(this.lock); }
                    this.schedule(); return;
                }
                let disk;
                try { disk = JSON.parse(await fs.promises.readFile(this.file, 'utf8')); }
                catch (error) { if (error.code !== 'ENOENT') throw error; disk = {}; }
                const merged = merge(base, local, disk);
                temp = this.file + `.${process.pid}.tmp`;
                await fs.promises.writeFile(temp, JSON.stringify(merged, null, 2), { mode: 0o600 });
                await fs.promises.rename(temp, this.file); temp = null;
                // Changes made while I/O was in flight must survive the persisted snapshot.
                const next = merge(local, this.cache || {}, merged), old = this.base;
                this.base = clone(merged);
                this.pending = this.revision !== revision;
                for (const name of Object.keys(this.cache)) if (!(name in next)) delete this.cache[name];
                for (const [name, value] of Object.entries(next)) {
                    if (!this.cache[name]) this.cache[name] = value;
                    else { for (const field of Object.keys(this.cache[name])) if (!(field in value)) delete this.cache[name][field]; Object.assign(this.cache[name], value); }
                }
                const stat = await fs.promises.stat(this.file);
                this.signature = this._cachedStamp = `${stat.mtimeMs}:${stat.size}:${stat.ino}`;
                this._lastStampTime = Date.now();
                this.onChange(old, merged, false);
            } catch (error) { this.onError(error); this.schedule(250); }
            finally {
                if (temp) { try { await fs.promises.unlink(temp); } catch (_) {} }
                if (lock) { try { await lock.close(); } catch (error) { this.onError(error); } try { await fs.promises.unlink(this.lock); } catch (_) {} }
            }
        })().finally(() => {
            this.flushing = null;
            if (this.pending) this.schedule();
        });
        return this.flushing;
    }
    flush() {
        if (this.flushing) return;
        if (!this.pending) return;
        let fd = null, temp = null;
        try {
            fs.mkdirSync(path.dirname(this.file), { recursive: true });
            fd = this.acquire();
            if (fd === null) { this.schedule(); return; }
            const disk = this.read();
            const merged = merge(this.base, this.cache || {}, disk);
            temp = this.file + `.${process.pid}.tmp`;
            fs.writeFileSync(temp, JSON.stringify(merged, null, 2), { mode: 0o600 });
            fs.renameSync(temp, this.file); temp = null;
            const old = this.base;
            this.base = clone(merged); this.signature = this.stamp(true); this.pending = false;
            // Reload merged values without replacing existing references.
            for (const name of Object.keys(this.cache)) if (!(name in merged)) delete this.cache[name];
            for (const [name, value] of Object.entries(merged)) {
                if (!this.cache[name]) this.cache[name] = value;
                else { for (const field of Object.keys(this.cache[name])) if (!(field in value)) delete this.cache[name][field]; Object.assign(this.cache[name], value); }
            }
            this.onChange(old, merged, false);
        } catch (error) { this.onError(error); this.schedule(250); }
        finally {
            if (temp) { try { fs.unlinkSync(temp); } catch (_) {} }
            if (fd !== null) { fs.closeSync(fd); try { fs.unlinkSync(this.lock); } catch (_) {} }
        }
    }
}
module.exports = { AccountStore, merge };
