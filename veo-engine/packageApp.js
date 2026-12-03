// Copies what the packaged app needs into <app dir> (Windows: resources/app, macOS:
// Vidora Studio.app/Contents/Resources/app). Used by package-win.js and package-mac.js.
// Only whitelisted source files are copied, so data/ (accounts, cookies, Chrome profiles,
// API key), cookie.txt, logs and downloads never end up in the package.
const fs = require('fs');
const path = require('path');
const ROOT = __dirname;
const pkg = require('./package.json');
// Build-time or dev-only modules not needed at runtime.
const SKIP_MODULES = new Set(['electron', '@electron', 'rcedit', 'innosetup-compiler', '.bin', '.package-lock.json']);
const SKIP_SOURCES = new Set(['package-win.js', 'package-mac.js', 'packageApp.js', 'patch-camoufox.js']);
// Files only used while programming (type definitions, source maps, TypeScript sources, docs).
// Thousands of tiny files make the installer slow, especially with antivirus scanning each one.
const DEV_FILE = /\.(d\.ts|d\.mts|d\.cts|map|ts|mts|cts|md|markdown|flow)$/i;

function copyApp(APP, { iconFiles = [] } = {}) {
    // App sources (whitelist).
    fs.mkdirSync(APP, { recursive: true });
    for (const name of fs.readdirSync(ROOT)) {
        if (/\.js$/.test(name) && !name.endsWith('.test.js') && !SKIP_SOURCES.has(name)) fs.copyFileSync(path.join(ROOT, name), path.join(APP, name));
    }
    for (const name of [...iconFiles, 'README.md']) fs.copyFileSync(path.join(ROOT, name), path.join(APP, name));
    fs.cpSync(path.join(ROOT, 'public'), path.join(APP, 'public'), { recursive: true });
    const runtimePkg = { name: pkg.name, productName: 'Vidora Studio', version: pkg.version, description: pkg.description, main: pkg.main, dependencies: pkg.dependencies };
    fs.writeFileSync(path.join(APP, 'package.json'), JSON.stringify(runtimePkg, null, 2));

    // Runtime node_modules (already installed and patched in the dev tree, for this OS / CPU).
    const modulesOut = path.join(APP, 'node_modules');
    fs.mkdirSync(modulesOut);
    for (const name of fs.readdirSync(path.join(ROOT, 'node_modules'))) {
        if (!SKIP_MODULES.has(name)) fs.cpSync(path.join(ROOT, 'node_modules', name), path.join(modulesOut, name), { recursive: true, dereference: true });
    }
    let pruned = 0;
    const prune = dir => {
        for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
            const full = path.join(dir, entry.name);
            if (entry.isDirectory()) { prune(full); continue; }
            if (DEV_FILE.test(entry.name) && !/^license/i.test(entry.name)) { fs.rmSync(full, { force: true }); pruned++; }
        }
    };
    prune(modulesOut);
    // The Claude SDK also ships an ES-module copy (.mjs) and its TypeScript sources that the app
    // (CommonJS require) never loads.
    const sdk = path.join(modulesOut, '@anthropic-ai', 'sdk');
    if (fs.existsSync(sdk)) {
        fs.rmSync(path.join(sdk, 'src'), { recursive: true, force: true });
        const dropMjs = dir => { for (const entry of fs.readdirSync(dir, { withFileTypes: true })) { const full = path.join(dir, entry.name); if (entry.isDirectory()) dropMjs(full); else if (entry.name.endsWith('.mjs')) { fs.rmSync(full); pruned++; } } };
        dropMjs(sdk);
    }
    console.log(`Đã bỏ ${pruned} file chỉ dùng khi lập trình khỏi bản đóng gói.`);
}

module.exports = { copyApp, SKIP_SOURCES };
