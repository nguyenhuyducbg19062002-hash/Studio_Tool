const { identity, classify } = require('./apiIngress');
function createGuard(queue, getProfiles) {
    const byIp = new Map(), total = { image: 0, video: 0, vids: 0 }, byAccount = { image: new Map(), video: new Map(), vids: new Map() }, cursor = new Map();
    return (req, res, next) => {
        if (process.env.FLOW_DISABLE_IP_LIMIT === '1') return next();
        if (req.ipAdmission) return next();
        const item = classify(req, getProfiles());
        if (!item) return next();
        const { kind, accounts } = item, ip = req.clientIdentity?.ip || identity(req).ip;
        const snapshot = queue.snapshot(), current = byIp.get(ip) || { image: 0, video: 0, vids: 0 };
        const key = kind + JSON.stringify(accounts), start = cursor.get(key) || 0;
        let account;
        for (let offset = 0; offset < accounts.length; offset++) {
            const a = accounts[(start + offset) % accounts.length];
            if (Math.max(byAccount[kind].get(a) || 0, snapshot.activeByAccount[kind]?.[a] || 0) < snapshot.perAccount[kind]) { account = a; break; }
        }
        const occupied = Math.max(total[kind], snapshot.active[kind] + snapshot.queued[kind]);
        const reason = current[kind] >= snapshot.limits[kind] ? 'IP đã đủ luồng ' + kind
            : occupied >= snapshot.limits[kind] ? 'API đã đủ luồng ' + kind
            : accounts.length && !account ? 'Tài khoản đã đủ luồng ' + kind : null;
        if (reason) {
            console.log(`${process.env.NO_COLOR ? '' : '\x1b[31m'}[429] IP ${ip} | ${kind} ${current[kind]}/${snapshot.limits[kind]} | ${reason}${process.env.NO_COLOR ? '' : '\x1b[0m'}`);
            return res.set('Retry-After', '1').status(429).json({ success: false, code: 'IP_CONCURRENCY_LIMIT_EXCEEDED', error: reason, ip, kind, active: current[kind], limit: snapshot.limits[kind] });
        }
        if (account) cursor.set(key, (accounts.indexOf(account) + 1) % accounts.length);
        current[kind]++; byIp.set(ip, current); total[kind]++;
        if (account) byAccount[kind].set(account, (byAccount[kind].get(account) || 0) + 1);
        let held = false, released = false;
        req.ipAdmission = {
            account,
            hold() { held = true; },
            release() {
                if (released) return; released = true;
                current[kind]--; total[kind]--;
                if (!Object.values(current).some(Boolean)) byIp.delete(ip);
                if (account) { const remaining = byAccount[kind].get(account) - 1; if (remaining) byAccount[kind].set(account, remaining); else byAccount[kind].delete(account); }
            }
        };
        const finish = () => { if (!held) req.ipAdmission.release(); };
        res.once('finish', finish); res.once('close', finish);
        next();
    };
}
module.exports = { createGuard };
