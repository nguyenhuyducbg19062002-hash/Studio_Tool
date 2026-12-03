const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const vm = require('vm');
const { EventEmitter } = require('events');
test('Desktop owns its dialog backend and starts Chrome when port 3366 is occupied', async () => {
    const urls = [], ports = []; let handlers, chromeStarts = 0, dialogParent;
    const windows = [];
    class Window extends EventEmitter {
        constructor() { super(); windows.push(this); this.webContents = { setWindowOpenHandler() {} }; }
        setMenuBarVisibility() {} loadURL(url) { urls.push(url); } isDestroyed() { return false; }
        static getFocusedWindow() { return windows[0]; }
        static getAllWindows() { return windows; }
    }
    const app = new EventEmitter();
    app.commandLine = { appendSwitch() {} }; app.whenReady = () => Promise.resolve();
    app.requestSingleInstanceLock = () => true; app.setAppUserModelId = () => {}; app.isPackaged = false;
    const http = { createServer() { const s = new EventEmitter(); s.listen = (port, host, cb) => { ports.push(port); setImmediate(() => port === 3366 ? s.emit('error', { code: 'EADDRINUSE' }) : cb()); }; return s; } };
    const mocks = {
        electron: { app, BrowserWindow: Window, dialog: { async showOpenDialog(parent) { dialogParent = parent; return { filePaths: ['C:\\output'], canceled: false }; } }, shell: {} },
        http, './server': { app: {}, setElectronHandlers(h) { handlers = h; } },
        './utils': { logDebug() {} }, './browserService': { async ensureBrowser() { chromeStarts++; return {}; } },
        child_process: { execSync() {} }
    };
    const env = { ...process.env, FLOW_API_MODE: '1' };
    vm.runInNewContext(fs.readFileSync('main.js', 'utf8'), { require: name => mocks[name] || require(name), process: { env, platform: process.platform, on() {} }, __dirname, console: { log() {}, warn() {}, error() {} }, setTimeout });
    for (let i = 0; i < 10 && !handlers; i++) await new Promise(r => setImmediate(r));
    assert.deepEqual(ports, [3366, 3367]);
    assert.equal(urls[0], 'http://127.0.0.1:3367');
    assert.equal(chromeStarts, 1);
    assert.equal(env.FLOW_API_MODE, undefined);
    assert.equal(await handlers.dialog({ properties: ['openDirectory'] }), 'C:\\output');
    assert.equal(dialogParent, windows[0]);
});
test('A second launch (desktop icon clicked again) quits instead of starting another backend', async () => {
    const ports = []; let quits = 0, chromeStarts = 0;
    const app = new EventEmitter();
    app.commandLine = { appendSwitch() {} }; app.whenReady = () => Promise.resolve();
    app.requestSingleInstanceLock = () => false; app.setAppUserModelId = () => {}; app.quit = () => { quits++; };
    const http = { createServer() { const s = new EventEmitter(); s.listen = (port, host, cb) => { ports.push(port); setImmediate(cb); }; return s; } };
    const mocks = {
        electron: { app, BrowserWindow: class extends EventEmitter { static getAllWindows() { return []; } }, dialog: {}, shell: {} },
        http, './server': { app: {}, setElectronHandlers() {} }, './utils': { logDebug() {} },
        './browserService': { async ensureBrowser() { chromeStarts++; return {}; } }, child_process: { execSync() {} }
    };
    vm.runInNewContext(fs.readFileSync('main.js', 'utf8'), { require: name => mocks[name] || require(name), process: { env: { ...process.env }, platform: process.platform, on() {} }, __dirname, console: { log() {}, warn() {}, error() {} }, setTimeout });
    for (let i = 0; i < 10; i++) await new Promise(r => setImmediate(r));
    assert.equal(quits, 1); assert.deepEqual(ports, []); assert.equal(chromeStarts, 0);
});
test('Browser start coalesces requests and restarts a closed Chrome', async t => {
    let fetcher, starts = 0, quits = 0;
    class Fetcher {
        async initBrowser() { starts++; await new Promise(r => setImmediate(r)); this.driver = { async getWindowHandle() {} }; this.isReady = true; return true; }
        async close() { quits++; this.driver = null; this.isReady = false; }
    }
    const exports = { exports: {} };
    vm.runInNewContext(fs.readFileSync('browserService.js', 'utf8'), { module: exports, require: name => name === './seleniumTokenFetcher' ? Fetcher : name === './captchaBrowserPool' ? require('./captchaBrowserPool') : name === './appConcurrency' ? { configuredThreads: () => 5, browserCount: () => 0 } : name === './generationQueue' ? { limits: { image: 5, video: 5, vids: 5 } } : { getSeleniumFetcher: () => fetcher, setSeleniumFetcher: v => { fetcher = v; }, logDebug() {} } });
    t.after(async () => { if (fetcher) await fetcher.close(); });
    const ensure = exports.exports.ensureBrowser;
    const [a, b] = await Promise.all([ensure(), ensure()]); assert.equal(a, b); assert.equal(starts, 1);
    await ensure(); assert.equal(starts, 1);
    fetcher.driver.getWindowHandle = async () => { throw new Error('closed'); };
    await Promise.all([ensure(), ensure()]); assert.equal(starts, 2); assert.equal(quits, 1);
});
