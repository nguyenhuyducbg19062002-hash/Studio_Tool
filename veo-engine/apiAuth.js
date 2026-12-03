const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const keyFile = path.join(require('./appPaths').WRITE_DIR, 'data', 'api-key.txt');
let cachedKey = null;
let lastKeyMtime = 0;

function readKey() {
    let key = process.env.FLOW_API_KEY;
    if (key && key.trim().length >= 32) return key.trim();

    fs.mkdirSync(path.dirname(keyFile), { recursive: true });
    if (!fs.existsSync(keyFile)) {
        try { fs.writeFileSync(keyFile, crypto.randomBytes(32).toString('hex') + '\n', { flag: 'wx', mode: 0o600 }); }
        catch (error) { if (error.code !== 'EEXIST') throw error; }
    }
    try {
        const stat = fs.statSync(keyFile);
        if (!cachedKey || stat.mtimeMs !== lastKeyMtime) {
            lastKeyMtime = stat.mtimeMs;
            cachedKey = fs.readFileSync(keyFile, 'utf8').trim();
        }
    } catch (_) {
        if (!cachedKey) cachedKey = fs.readFileSync(keyFile, 'utf8').trim();
    }
    if (!cachedKey || cachedKey.length < 32) throw new Error('FLOW_API_KEY / data/api-key.txt phải có ít nhất 32 ký tự');
    return cachedKey;
}
function createAuth(fixedKey, apiOnly = false) {
    return (req, res, next) => {
        const url = req.originalUrl || req.url || '';
        if (!apiOnly && !/^\/api\/v1(?:\/|\?|$)/i.test(url)) return next();
        if (req.method === 'OPTIONS') return res.sendStatus(204);

        let activeKey;
        try {
            activeKey = fixedKey || readKey();
        } catch (e) {
            return res.status(500).json({ success: false, error: e.message });
        }
        if (!process.env.FLOW_API_KEY && fs.existsSync(keyFile)) {
            try {
                const current = readKey();
                if (current) activeKey = current;
            } catch (_) {}
        }
        const expected = crypto.createHash('sha256').update(activeKey).digest();

        const bearer = /^Bearer\s+(.+)$/i.exec(req.headers.authorization || '');
        const supplied = req.headers['x-api-key'] || (bearer && bearer[1]) || req.query.key || (req.cookies && req.cookies.api_key) || '';
        if (typeof supplied !== 'string' || !crypto.timingSafeEqual(expected, crypto.createHash('sha256').update(supplied).digest())) {
            return res.status(401).json({ success: false, error: 'UNAUTHORIZED: API key thiếu hoặc không đúng' });
        }
        next();
    };
}
function installAuth(app) {
    app.use(createAuth(null, process.env.FLOW_API_MODE === '1'));
    if (process.env.FLOW_API_MODE === '1') console.log('[API] Authentication enabled. Key file: data/api-key.txt (hoặc FLOW_API_KEY từ môi trường).');
}
module.exports = { installAuth, createAuth, readKey };
