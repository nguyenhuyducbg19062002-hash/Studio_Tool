// Windows: antivirus / indexer / Excel can hold a file for a moment right after it is written,
// so open / rename fails with EPERM, EBUSY or EACCES. Retry briefly instead of failing a save.
const fs = require('fs');
const RETRY = new Set(['EPERM', 'EBUSY', 'EACCES']);
const pause = ms => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);

function retry(action, attempts = 8) {
    for (let i = 0; ; i++) {
        try { return action(); } catch (error) {
            if (!RETRY.has(error.code) || i >= attempts - 1) throw error;
            pause(25 * (i + 1));
        }
    }
}
// Write next to the target and rename into place, so a reader never sees half a file.
function writeAtomic(file, data) {
    const temporary = `${file}.${process.pid}.${Date.now()}.tmp`;
    retry(() => fs.writeFileSync(temporary, data));
    try { retry(() => fs.renameSync(temporary, file)); } catch (error) { try { fs.rmSync(temporary, { force: true }); } catch (_) {} throw error; }
}
const renameSync = (from, to) => retry(() => fs.renameSync(from, to));

module.exports = { retry, writeAtomic, renameSync };
