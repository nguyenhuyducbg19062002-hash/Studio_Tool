const fs = require('fs');
const path = require('path');
class AppConcurrency {
    constructor(file = path.join(require('./appPaths').WRITE_DIR, 'data', 'app-concurrency.json')) { this.file = file; }
    read() {
        try {
            const value = JSON.parse(fs.readFileSync(this.file, 'utf8'));
            if (Number.isSafeInteger(value.threads) && value.threads >= 1 && value.threads <= 100000) return value;
        } catch (_) {}
        return null;
    }
    save(threads, captchaBrowsers = this.read()?.captchaBrowsers ?? 0) {
        if (!Number.isSafeInteger(threads) || threads < 1 || threads > 100000) throw new Error('Số luồng app phải là số nguyên từ 1 đến 100000');
        if (!Number.isInteger(captchaBrowsers) || captchaBrowsers < 0 || captchaBrowsers > 10) throw new Error('Số Chrome phải từ 1–10, hoặc 0 để tự động');
        const value = { threads, captchaBrowsers, updatedAt: new Date().toISOString() };
        fs.mkdirSync(path.dirname(this.file), { recursive: true });
        // Electron and the API may save concurrently; use a unique atomic temp file.
        const temp = `${this.file}.${process.pid}.${require('crypto').randomUUID()}.tmp`;
        try { fs.writeFileSync(temp, JSON.stringify(value, null, 2)); fs.renameSync(temp, this.file); }
        finally { if (fs.existsSync(temp)) fs.unlinkSync(temp); }
        return value;
    }
    configuredThreads(limits) { return this.read()?.threads ?? Math.max(...Object.values(limits)); }
    browserCount() { const value = this.read()?.captchaBrowsers; return Number.isInteger(value) && value >= 0 && value <= 10 ? value : 0; }
}
module.exports = new AppConcurrency();
module.exports.AppConcurrency = AppConcurrency;
