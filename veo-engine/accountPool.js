// Accounts taken out of rotation after an account-level failure (login, quota, credit).
// Scenes waiting for a benched account move to the remaining accounts of the same run.
// Content errors (policy, input image) never bench an account: another account would
// reject the same prompt, so those scenes are reported for the user to fix instead.
const flowError = require('./flowError');
const TTL_MS = Object.freeze({
    authentication: 30 * 60 * 1000,
    forbidden: 30 * 60 * 1000,
    'daily-quota': 6 * 60 * 60 * 1000,
    credit: 60 * 60 * 1000,
    locked: 60 * 60 * 1000
});
const LABELS = Object.freeze({
    authentication: 'Cookie hết hạn / đăng nhập lỗi',
    forbidden: 'Google từ chối truy cập (403)',
    'daily-quota': 'Hết lượt tạo trong ngày',
    credit: 'Hết credit',
    locked: 'Tài khoản đang khóa credit'
});
const benched = new Map();
let now = () => Date.now();
function issue(error) {
    if (!error) return null;
    if (error.code === 900 || /CREDIT_LOCKED/.test(error.message || '')) return 'locked';
    const text = `${error.code || ''} ${error.message || ''}`.toUpperCase();
    if (/PUBLIC_ERROR_[A-Z_]*(CREDIT|INSUFFICIENT|BALANCE)/.test(text)) return 'credit';
    const kind = flowError.kind(error);
    return ['authentication', 'forbidden', 'daily-quota'].includes(kind) ? kind : null;
}
function bench(account, reason, error) {
    const at = now();
    const entry = { account, reason, label: LABELS[reason] || reason, until: at + (TTL_MS[reason] || 30 * 60 * 1000), at, error: String(error?.message || error || '').slice(0, 300) };
    benched.set(account, entry);
    return entry;
}
function isBenched(account) {
    const entry = benched.get(account);
    if (!entry) return false;
    if (entry.until <= now()) { benched.delete(account); return false; }
    return true;
}
function available(accounts) { return accounts.filter(account => !isBenched(account)); }
function list() { for (const account of [...benched.keys()]) isBenched(account); return [...benched.values()].map(e => ({ ...e })); }
function release(account) { return account ? benched.delete(account) : (benched.clear(), true); }
function install(app) {
    app.get('/api/studio/account-pool', (req, res) => res.set('Cache-Control', 'no-store').json({ success: true, benched: list() }));
    app.post('/api/studio/account-pool/release', (req, res) => { release(typeof req.body?.account === 'string' ? req.body.account : undefined); res.json({ success: true, benched: list() }); });
}
module.exports = { issue, bench, isBenched, available, list, release, install, LABELS, TTL_MS, _setClock: fn => { now = fn; } };
