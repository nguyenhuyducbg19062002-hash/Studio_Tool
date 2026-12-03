const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

function profileName(name, type = 'normal') {
    const tier = String(type).toLowerCase();
    if (!['normal', 'pro', 'ultra'].includes(tier)) throw new Error('Loại tài khoản không hợp lệ');
    const base = String(name || '').trim().replace(/^(normal|pro|ultra)_/i, '').trim();
    if (!base || base === '__multi__') throw new Error('Tên profile không hợp lệ');
    return `${tier}_${base}`;
}
function profileDirectory(root, name) {
    const hash = crypto.createHash('sha256').update(name).digest('hex').slice(0, 16);
    const label = name.replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 48);
    return path.join(root, `${label}_${hash}`);
}
function migrateAccounts(file, root) {
    if (!fs.existsSync(file)) return;
    const accounts = JSON.parse(fs.readFileSync(file, 'utf8'));
    if (Object.values(accounts).every(p => p.identityVersion === 1)) return;
    const migrated = {};
    const moves = {};
    for (const [old, p] of Object.entries(accounts)) {
        const name = profileName(old, p.type || 'normal');
        if (migrated[name]) throw new Error(`Trùng profile khi chuyển đổi: ${name}`);
        const target = profileDirectory(root, name);
        const legacy = p.profileDir || path.join(root, old.replace(/[^a-zA-Z0-9_\u00C0-\u024F\u1EA0-\u1EF9-]/g, '_'));
        const source = path.resolve(legacy);
        if (source !== target && fs.existsSync(source)) {
            if (!source.startsWith(path.resolve(root) + path.sep)) throw new Error('Thư mục profile nằm ngoài data/profiles');
            if (!fs.existsSync(target)) fs.cpSync(source, target, { recursive: true, filter: src => !['SingletonLock', 'SingletonSocket', 'DevToolsActivePort'].includes(path.basename(src)) });
        }
        migrated[name] = { ...p, name, profileDir: target, identityVersion: 1 };
        moves[old] = name;
    }
    const backup = file + '.before-tier-names.bak';
    if (!fs.existsSync(backup)) fs.copyFileSync(file, backup);
    fs.writeFileSync(file + '.tier-migration.tmp', JSON.stringify(migrated, null, 2));
    fs.renameSync(file + '.tier-migration.tmp', file);
    fs.writeFileSync(path.join(path.dirname(file), 'profile-name-migration.json'), JSON.stringify(moves, null, 2));
}
module.exports = { profileName, profileDirectory, migrateAccounts };
