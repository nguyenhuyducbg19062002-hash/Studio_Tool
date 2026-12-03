// Windows desktop shortcut for the packaged (portable) app.
// - First run of VidoraStudio.exe creates "Vidora Studio.lnk" on the Desktop.
// - If the app folder was moved, an existing shortcut is re-pointed to the new exe.
// - A shortcut the user deleted is not recreated on every launch; run the exe with
//   --create-shortcut (TAO_SHORTCUT.bat) to create it again.
const fs = require('fs');
const path = require('path');
const APP_ID = 'com.vidora.studio';
const NAME = 'Vidora Studio';
function readState(file) { try { return JSON.parse(fs.readFileSync(file, 'utf8')); } catch (_) { return null; } }
function writeState(file, value) { try { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, JSON.stringify(value, null, 2)); } catch (_) {} }
function ensure({ app, shell, force = false, platform = process.platform, stateFile = path.join(require('./appPaths').WRITE_DIR, 'data', 'desktop-shortcut.json'), iconPath = path.join(__dirname, 'icon.ico') }) {
    if (platform !== 'win32' || !app.isPackaged) return { status: 'skipped' };
    const target = app.getPath('exe');
    // Installed with VidoraStudio-Setup.exe: the installer owns the Desktop / Start Menu icons.
    if (fs.existsSync(path.join(path.dirname(target), 'installed-by-setup'))) return { status: 'installer' };
    const link = path.join(app.getPath('desktop'), `${NAME}.lnk`);
    const options = { target, cwd: path.dirname(target), description: NAME, icon: fs.existsSync(iconPath) ? iconPath : target, iconIndex: 0, appUserModelId: APP_ID };
    const state = readState(stateFile);
    let status = 'unchanged';
    try {
        if (fs.existsSync(link)) {
            let current = null;
            try { current = shell.readShortcutLink(link); } catch (_) {}
            if (!current || path.resolve(current.target || '') !== path.resolve(target) || current.icon !== options.icon) {
                status = shell.writeShortcutLink(link, 'replace', options) ? 'updated' : 'failed';
            }
        } else if (force || !state?.created) {
            status = shell.writeShortcutLink(link, 'create', options) ? 'created' : 'failed';
        } else {
            status = 'deleted-by-user';
        }
    } catch (error) {
        return { status: 'failed', error: error.message, link };
    }
    if (status !== 'failed') writeState(stateFile, { created: true, target, link, updatedAt: new Date().toISOString() });
    return { status, link };
}
module.exports = { ensure, APP_ID, NAME };
