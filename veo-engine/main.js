require('./zstdPolyfill');
// Size libuv's native worker pool before loading modules that use fs/sharp/crypto.
// Network generation remains async I/O; this pool mainly helps downloads and image work.
const os = require('os');
const logicalCores = typeof os.availableParallelism === 'function'
    ? os.availableParallelism()
    : os.cpus().length;
process.env.UV_THREADPOOL_SIZE = process.env.UV_THREADPOOL_SIZE
    || String(Math.min(64, Math.max(8, logicalCores * 2)));

// Ensure UTF-8 Console encoding on Windows
if (process.platform === 'win32') {
    try {
        require('child_process').execSync('chcp 65001>nul', { stdio: 'ignore' });
    } catch (_) {}
}

// macOS apps opened from Finder / the Dock get a bare PATH (/usr/bin:/bin...). Add the usual
// Homebrew / user locations so the Claude CLI (and the node it needs) can be found.
if (process.platform === 'darwin') {
    const home = os.homedir();
    const extra = ['/opt/homebrew/bin', '/usr/local/bin', `${home}/.local/bin`, `${home}/.npm-global/bin`];
    const parts = (process.env.PATH || '').split(':').filter(Boolean);
    process.env.PATH = [...parts, ...extra.filter(p => !parts.includes(p))].join(':');
}

// The desktop backend needs native dialogs and must not inherit API-only auth.
delete process.env.FLOW_API_MODE;
const { app, BrowserWindow, dialog, shell } = require('electron');
const path = require('path');
const http = require('http');

// Chromium enables hardware acceleration by default. Do NOT force the
// experimental GPU switches (zero-copy, native GPU memory buffers, OOP canvas,
// forced ANGLE backend): on many Windows GPUs/drivers they make the window
// flicker / flash black while the page animates (snow canvas, blur panels).
// Only keep the switches that stop Chromium from throttling a hidden window.
app.commandLine.appendSwitch('disable-renderer-backgrounding');
app.commandLine.appendSwitch('disable-background-timer-throttling');
app.commandLine.appendSwitch('disable-backgrounding-occluded-windows');

const { app: expressApp, setElectronHandlers } = require('./server');
const { logDebug } = require('./utils');

process.on('uncaughtException', (err) => {
    logDebug(`[MAIN UNCAUGHT] ${err ? (err.stack || err.message) : err}`);
});
process.on('unhandledRejection', (reason) => {
    logDebug(`[MAIN UNHANDLED] ${reason ? (reason.stack || reason.message) : reason}`);
});

let mainWindow = null;
let serverInstance = null;
let seleniumFetcher = null;
const DEFAULT_PORT = 3366;

function startExpressServer(port = DEFAULT_PORT) {
    return new Promise((resolve, reject) => {
        const server = http.createServer(expressApp);
        server.timeout = 0;
        server.keepAliveTimeout = 0;
        server.headersTimeout = 0;
        server.requestTimeout = 0;
        server.on('error', (err) => {
            if (err.code === 'EADDRINUSE') {
                console.log(`Port ${port} in use, trying ${port + 1}...`);
                resolve(startExpressServer(port + 1));
            } else {
                reject(err);
            }
        });
        server.listen(port, process.env.HOST || '127.0.0.1', () => {
            serverInstance = server;
            console.log(`🚀 [AutoViralX Electron] Server running on http://127.0.0.1:${port}`);
            resolve(port);
        });
    });
}

let currentPort = DEFAULT_PORT;
const profileWindows = {};

function createProfileWindow(port, profileName) {
    if (!profileName) return null;
    const cleanName = String(profileName).trim();
    if (profileWindows[cleanName] && !profileWindows[cleanName].isDestroyed()) {
        profileWindows[cleanName].focus();
        return profileWindows[cleanName];
    }

    const iconPath = path.join(__dirname, 'icon.ico');
    const win = new BrowserWindow({
        width: 1320,
        height: 850,
        minWidth: 1000,
        minHeight: 650,
        title: `[Profile: ${cleanName}] Vidora Studio`,
        icon: iconPath,
        backgroundColor: '#090d18',
        show: false,
        webPreferences: {
            nodeIntegration: false,
            contextIsolation: true,
            sandbox: false
        }
    });

    win.setMenuBarVisibility(false);
    win.loadURL(`http://127.0.0.1:${port}/?profile=${encodeURIComponent(cleanName)}`);

    win.once('ready-to-show', () => {
        win.show();
        win.focus();
    });

    win.webContents.setWindowOpenHandler(({ url }) => {
        if (url.startsWith('http:') || url.startsWith('https:')) {
            if (url.includes('127.0.0.1') || url.includes('localhost')) {
                try {
                    const parsedUrl = new URL(url);
                    const prof = parsedUrl.searchParams.get('profile');
                    if (prof) {
                        createProfileWindow(port, prof);
                        return { action: 'deny' };
                    }
                } catch (_) {}
            }
            shell.openExternal(url);
            return { action: 'deny' };
        }
        return { action: 'allow' };
    });

    profileWindows[cleanName] = win;
    win.on('closed', () => {
        delete profileWindows[cleanName];
    });

    return win;
}

function createWindow(port) {
    currentPort = port;
    const iconPath = path.join(__dirname, 'icon.ico');

    mainWindow = new BrowserWindow({
        width: 1360,
        height: 880,
        minWidth: 1100,
        minHeight: 700,
        title: "Vidora Studio",
        icon: iconPath,
        backgroundColor: '#090d18',
        show: false,
        webPreferences: {
            nodeIntegration: false,
            contextIsolation: true,
            sandbox: false
        }
    });

    // Remove default menu bar for clean modern app look
    mainWindow.setMenuBarVisibility(false);

    // Setup native dialog bridge
    setElectronHandlers({
        dialog: async (options) => {
            const parent = BrowserWindow.getFocusedWindow() || mainWindow;
            if (!parent || parent.isDestroyed()) throw new Error('Cửa sổ ứng dụng chưa sẵn sàng');
            const res = await dialog.showOpenDialog(parent, options);
            if (res.canceled || !res.filePaths || res.filePaths.length === 0) return null;
            return options.properties && options.properties.includes('multiSelections')
                ? res.filePaths
                : res.filePaths[0];
        },
        openFolder: (targetPath) => {
            shell.openPath(targetPath);
        },
        openProfileWindow: (profileName) => {
            return createProfileWindow(currentPort, profileName);
        }
    });

    // Load local Express web app
    mainWindow.loadURL(`http://127.0.0.1:${port}`);
    mainWindow.once('ready-to-show', () => {
        if (mainWindow) {
            mainWindow.show();
            mainWindow.focus();
            mainWindow.setAlwaysOnTop(true);
            setTimeout(() => {
                if (mainWindow) mainWindow.setAlwaysOnTop(false);
            }, 600);
        }
    });

    mainWindow.on('closed', () => {
        mainWindow = null;
    });

    // Open external links in default browser or open profile window if internal
    mainWindow.webContents.setWindowOpenHandler(({ url }) => {
        if (url.startsWith('http:') || url.startsWith('https:')) {
            if (url.includes('127.0.0.1') || url.includes('localhost')) {
                try {
                    const parsedUrl = new URL(url);
                    const prof = parsedUrl.searchParams.get('profile');
                    if (prof) {
                        createProfileWindow(port, prof);
                        return { action: 'deny' };
                    }
                } catch (_) {}
            }
            shell.openExternal(url);
            return { action: 'deny' };
        }
        return { action: 'allow' };
    });
}

const isExternalServer = false;

// Background Selenium Token Fetcher initialization
async function initSelenium() {
    try {
        seleniumFetcher = await require('./browserService').ensureBrowser();
    } catch (e) {
        console.warn("⚠️ Selenium khởi động thất bại (không ảnh hưởng đến các tính năng khác):", e.message);
    }
}

// One running copy only: clicking the desktop icon again focuses the open window instead of
// starting a second backend, captcha Chrome and writer of the same data/ folder.
const desktopShortcut = require('./desktopShortcut');
if (process.platform === 'win32') app.setAppUserModelId(desktopShortcut.APP_ID);
const ownsInstance = app.requestSingleInstanceLock();
if (!ownsInstance) app.quit();
app.on('second-instance', (event, argv) => {
    if (argv.includes('--create-shortcut')) logDebug(`[SHORTCUT] ${JSON.stringify(desktopShortcut.ensure({ app, shell, force: true }))}`);
    const win = mainWindow && !mainWindow.isDestroyed() ? mainWindow : BrowserWindow.getAllWindows()[0];
    if (win) { if (win.isMinimized()) win.restore(); win.show(); win.focus(); }
});

app.whenReady().then(async () => {
    if (!ownsInstance) return;
    try {
        // An external Node/PM2 backend cannot receive this process's native dialog handlers.
        const port = await startExpressServer(DEFAULT_PORT);
        createWindow(port);
        initSelenium();
    } catch (err) {
        console.error("Lỗi khởi động ứng dụng Electron:", err);
    }
    try { logDebug(`[SHORTCUT] ${JSON.stringify(desktopShortcut.ensure({ app, shell, force: process.argv.includes('--create-shortcut') }))}`); } catch (_) {}

    app.on('activate', () => {
        if (BrowserWindow.getAllWindows().length === 0) {
            createWindow(currentPort);
        }
    });
});

app.on('window-all-closed', async () => {
    if (!isExternalServer) {
        if (seleniumFetcher) {
            try {
                await seleniumFetcher.close();
            } catch (e) {}
        }
        if (serverInstance) {
            serverInstance.close();
        }
    }
    if (process.platform !== 'darwin') {
        app.quit();
    }
});

app.on('before-quit', async () => {
    if (!isExternalServer && seleniumFetcher) {
        try {
            await seleniumFetcher.close();
        } catch (e) {}
    }
});
