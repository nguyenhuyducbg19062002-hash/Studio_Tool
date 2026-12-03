const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const shortcut = require('./desktopShortcut');

test('desktop shortcut: created on first packaged run, re-pointed after a move, not forced back after deletion', t => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'vidora-shortcut-'));
    t.after(() => { const target = path.resolve(dir); assert.ok(path.basename(target).startsWith('vidora-shortcut-')); fs.rmSync(target, { recursive: true, force: true }); });
    const desktop = path.join(dir, 'Desktop'); fs.mkdirSync(desktop);
    const icon = path.join(dir, 'icon.ico'); fs.writeFileSync(icon, 'ico');
    const links = new Map(), writes = [];
    // Fake Electron shell: a .lnk is a file whose content is the JSON options.
    const shell = {
        writeShortcutLink(link, op, options) { writes.push(op); fs.writeFileSync(link, JSON.stringify(options)); links.set(link, options); return true; },
        readShortcutLink(link) { return JSON.parse(fs.readFileSync(link, 'utf8')); }
    };
    let exe = path.join(dir, 'A', 'VidoraStudio.exe');
    const app = { isPackaged: true, getPath: name => name === 'exe' ? exe : name === 'desktop' ? desktop : dir };
    const run = (extra = {}) => shortcut.ensure({ app, shell, platform: 'win32', stateFile: path.join(dir, 'data', 'desktop-shortcut.json'), iconPath: icon, ...extra });
    const link = path.join(desktop, 'Vidora Studio.lnk');

    assert.equal(run().status, 'created');
    assert.deepEqual({ target: links.get(link).target, icon: links.get(link).icon, id: links.get(link).appUserModelId }, { target: exe, icon, id: 'com.vidora.studio' });
    assert.equal(run().status, 'unchanged', 'nothing rewritten on a normal second launch');
    exe = path.join(dir, 'B', 'VidoraStudio.exe');
    assert.equal(run().status, 'updated', 'moving the app folder re-points the shortcut');
    assert.equal(shell.readShortcutLink(link).target, exe);
    fs.rmSync(link);
    assert.equal(run().status, 'deleted-by-user', 'a deleted shortcut is not recreated on every launch');
    assert.equal(fs.existsSync(link), false);
    assert.equal(run({ force: true }).status, 'created', 'TAO_SHORTCUT.bat (--create-shortcut) recreates it');
    assert.deepEqual(writes, ['create', 'replace', 'create']);
    // Installed with the setup: the installer's icons are left alone, even if the user unticked them.
    fs.mkdirSync(path.dirname(exe), { recursive: true }); fs.writeFileSync(path.join(path.dirname(exe), 'installed-by-setup'), '1.0.0'); fs.rmSync(link);
    assert.equal(run({ force: true }).status, 'installer'); assert.equal(fs.existsSync(link), false);
    // Dev runs (npm start) and other platforms never touch the desktop.
    assert.equal(shortcut.ensure({ app: { ...app, isPackaged: false }, shell, platform: 'win32' }).status, 'skipped');
    assert.equal(shortcut.ensure({ app, shell, platform: 'darwin' }).status, 'skipped');
});
