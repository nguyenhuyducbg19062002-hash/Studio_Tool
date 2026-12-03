const { resolveImageModel } = require('./bananaModels');
function allows(endpoint, data = {}) {
    if (endpoint === '/api/v1/generate' && data.videoModel === 'vids') return false;
    if (['/generate-image-pro', '/generate-video', '/generate-extend', '/api/v1/generate'].includes(endpoint) && data.resolution !== undefined) {
        const image = endpoint === '/generate-image-pro' || ['text-to-image', 'image-to-image'].includes(data.mode);
        try {
            if (require('./public/mediaQuality').normalize(image ? 'image' : 'video', data.resolution) !== (image ? '1080p' : '720p')) return false;
        } catch (_) { return false; }
    }
    if (endpoint === '/generate-image-pro' || endpoint === '/api/v1/generate' && ['text-to-image', 'image-to-image'].includes(data.mode)) {
        try { resolveImageModel(data.imageModel); return true; } catch (_) { return false; }
    }
    if (!['/generate-video', '/generate-extend', '/api/v1/generate'].includes(endpoint)) return false;
    if (['upscale-image', 'upscale-video', 'edit-video'].includes(data.mode)) return false;
    const model = String(data.videoModel || 'veo_3_lite').toLowerCase();
    if (model === 'veo_3_1_t2v_lite_4s') return false;
    return model.startsWith('veo_') && !/omi|omni|abra/.test(model) && (/low_priority|0credit|relax/.test(model) || data.relaxed === true);
}
function blocked(profile, endpoint, data) { return String(profile?.type || '').toLowerCase() === 'ultra' && profile.creditLocked === true && !allows(endpoint, data); }
function error(account) {
    const e = new Error(`CREDIT_LOCKED: Tài khoản Ultra ${account} đã khóa credit; chỉ dùng Banana hoặc video 0 credit`);
    e.code = 900; e.httpStatus = 403; e.permanent = true; return e;
}
function assertAllowed(account, endpoint, data) {
    if (blocked(require('./utils').getAccounts()[account], endpoint, data)) throw error(account);
}
function middleware(getAccounts) {
    return (req, res, next) => {
        const profiles = getAccounts(), classified = require('./apiIngress').classify(req, profiles);
        if (!classified) return next();
        const data = req.path === '/api/generation-jobs' ? req.body?.data || {} : req.body || {};
        const endpoint = req.path === '/api/generation-jobs' ? req.body?.endpoint : req.path;
        const denied = classified.accounts.filter(a => blocked(profiles[a], endpoint, data));
        if (!denied.length) return next();
        const eligible = classified.accounts.filter(a => !denied.includes(a));
        if (req.path === '/api/v1/generate' && eligible.length && (!req.body.account || req.body.account === 'auto')) {
            req.body.accounts = eligible; return next();
        }
        // Multi-account studio run: drop credit-locked accounts, keep the rest.
        if (req.path === '/api/generation-jobs' && Array.isArray(req.body.accounts) && req.body.accounts.length > 1 && eligible.length) {
            req.body.accounts = eligible; return next();
        }
        const e = error(denied.join(', '));
        return res.status(403).json({ success: false, code: 900, errorCode: 900, error: e.message, retryable: false });
    };
}
module.exports = { allows, blocked, assertAllowed, middleware, error };
