// Where the app writes its own data (accounts, cookies, Chrome profiles, logs, downloads, temp).
// Windows / running from source: next to the code, as always.
// macOS .app bundle: the bundle is signed and read-only, so data lives in
// ~/Library/Application Support/Vidora Studio (kept across updates of the app).
// VIDORA_HOME overrides both.
const os = require('os');
const path = require('path');

function resolveWriteDir({ env = process.env, platform = process.platform, codeDir = __dirname, home = os.homedir() } = {}) {
    if (env.VIDORA_HOME) return path.resolve(env.VIDORA_HOME);
    if (platform === 'darwin' && /\.app[\/]Contents[\/]Resources[\/]/.test(codeDir + path.sep)) {
        return path.join(home, 'Library', 'Application Support', 'Vidora Studio');
    }
    return path.resolve(codeDir);
}

const WRITE_DIR = resolveWriteDir();
require('fs').mkdirSync(WRITE_DIR, { recursive: true });

// Chrome / Edge locations on macOS and Linux (the Windows ones are listed where they are used).
function unixBrowsers(home = os.homedir()) {
    return [
        '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
        path.join(home, 'Applications', 'Google Chrome.app', 'Contents', 'MacOS', 'Google Chrome'),
        '/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge',
        '/usr/bin/google-chrome', '/usr/bin/google-chrome-stable', '/usr/bin/chromium', '/usr/bin/chromium-browser'
    ];
}

module.exports = { WRITE_DIR, resolveWriteDir, unixBrowsers };
