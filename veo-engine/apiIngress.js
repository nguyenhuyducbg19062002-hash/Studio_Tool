const proxyaddr = require('proxy-addr');
const { isIP } = require('net');
// https://www.cloudflare.com/ips/ (verified 2026-10-12).
const cloudflare = proxyaddr.compile(['103.21.244.0/22','103.22.200.0/22','103.31.4.0/22','104.16.0.0/13','104.24.0.0/14','108.162.192.0/18','131.0.72.0/22','141.101.64.0/18','162.158.0.0/15','172.64.0.0/13','173.245.48.0/20','188.114.96.0/20','190.93.240.0/20','197.234.240.0/22','198.41.128.0/17','2400:cb00::/32','2606:4700::/32','2803:f800::/32','2405:b500::/32','2405:8100::/32','2a06:98c0::/29','2c0f:f248::/32']);
const normalize = ip => String(ip || '').replace(/^::ffff:/, '');
function identity(req, trusted = process.env.FLOW_TRUSTED_PROXIES || '') {
    const peer = normalize(req.socket?.remoteAddress || req.connection?.remoteAddress);
    const extra = trusted ? proxyaddr.compile(trusted.split(',').map(s => s.trim()).filter(Boolean)) : () => false;
    const trust = ip => cloudflare(ip) || extra(ip);
    const chain = proxyaddr.all(req, trust);
    const edge = chain.find(ip => cloudflare(ip));
    const cf = req.headers['cf-connecting-ip'];
    // Only honor Cloudflare's header if every hop up to a Cloudflare edge is trusted.
    const ip = edge && typeof cf === 'string' && isIP(cf.trim()) ? cf.trim() : chain.at(-1) || peer;
    return { ip: normalize(ip), peer, source: edge ? 'Cloudflare' : extra(peer) ? 'Trusted proxy' : 'Direct' };
}
function logger(req, res, next) {
    if (req.apiLogAttached) return next();
    req.clientIdentity = identity(req);
    if (!/^\/api\//.test(req.path)) return next();
    req.apiLogAttached = true;
    const started = Date.now();
    const originalJson = res.json;
    res.json = function (body) {
        if (body && (body.success === false || body.error) && req.path !== '/api/admin/debug') {
            require('./adminDebug').record(`${req.method} ${req.path} | ${JSON.stringify({ code: body.code, error: body.error, message: body.message })}`, 'error');
        }
        return originalJson.call(this, body);
    };
    res.once('finish', () => {
        if (res.statusCode >= 400 && req.path !== '/api/admin/debug') require('./adminDebug').record(`HTTP ${res.statusCode} | ${req.method} ${(req.originalUrl || req.url).split('?')[0]} | ${Date.now() - started}ms`, 'error');
        const color = process.env.NO_COLOR ? '' : res.statusCode >= 400 ? '\x1b[31m' : '\x1b[32m';
        const clean = value => String(value).replace(/[\x00-\x1f\x7f]/g, '').slice(0, 160);
        console.log(`${color}[API ${res.statusCode}] ${new Date().toISOString()} | IP ${clean(req.clientIdentity.ip)} | ${req.clientIdentity.source} via ${clean(req.clientIdentity.peer)} | ${req.method} ${clean((req.originalUrl || req.url).split('?')[0])} | ${Date.now() - started}ms${color ? '\x1b[0m' : ''}`);
    });
    next();
}
const endpoints = new Set(['/generate-video','/generate-extend','/generate-image-pro','/upscale-pro-image','/upscale-video','/generate-vids','/api/generate-gemini-image']);
function classify(req, profiles) {
    const path = req.path;
    if (req.method !== 'POST') return null;
    let data = req.body || {}, endpoint = path;
    if (path === '/api/generation-jobs') { endpoint = data.endpoint; data = { ...(data.data || {}), account: data.acc, accounts: Array.isArray(data.accounts) && data.accounts.length ? data.accounts : undefined }; }
    else if (path !== '/api/v1/generate' && !endpoints.has(path)) return null;
    if (path === '/api/generation-jobs' && !endpoints.has(endpoint)) return null;
    const kind = endpoint === '/generate-vids' || data.videoModel === 'vids' ? 'vids' : ['text-to-image', 'image-to-image', 'upscale-image'].includes(data.mode) || /image/.test(endpoint) && path !== '/api/v1/generate' ? 'image' : 'video';
    const fixed = data.account || req.query?.acc;
    const accounts = Array.isArray(data.accounts) ? [...new Set(data.accounts)] : fixed && fixed !== 'auto' ? [fixed] : Object.keys(profiles).filter(a => (profiles[a].type || 'normal') === data.tier);
    return { kind, accounts };
}
module.exports = { identity, logger, classify };
