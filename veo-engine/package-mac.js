// Builds the macOS app and its installer. Run it ON A MAC, in the project folder:
//   npm install          (gets Electron, sharp, ffmpeg... built for this Mac: Apple M-chip or Intel)
//   npm run dist:mac
// Result: dist/VidoraStudio-<version>-mac-<arm64|x64>.dmg (open it, drag Vidora Studio into Applications).
// The app is signed ad hoc (no paid Apple Developer certificate): on the Mac that built it, it opens
// normally; on another Mac, macOS asks once (see HUONG_DAN_MAC.txt).
// App data (accounts, cookies, Chrome profiles, logs) lives in ~/Library/Application Support/Vidora Studio,
// see appPaths.js, so updating the app never touches it.
const fs = require('fs');
const os = require('os');
const path = require('path');
const { execFileSync } = require('child_process');
const ROOT = __dirname;
const pkg = require('./package.json');

if (process.platform !== 'darwin') {
    console.error('package-mac.js phải chạy trên máy Mac (chỉ macOS mới tạo được .app / .dmg). Trên Windows dùng: node package-win.js');
    process.exit(1);
}
const run = (cmd, args) => execFileSync(cmd, args, { stdio: 'inherit' });
const arch = process.arch; // arm64 = Apple M1-M4, x64 = Intel
const OUT_ROOT = path.join(ROOT, 'dist');
const OUT = path.join(OUT_ROOT, `mac-${arch}`);
const STAGE = path.join(OUT, 'dmg');
const BUNDLE = path.join(STAGE, 'Vidora Studio.app');
const ELECTRON_APP = path.join(ROOT, 'node_modules', 'electron', 'dist', 'Electron.app');
if (!fs.existsSync(ELECTRON_APP)) throw new Error('Thiếu node_modules/electron/dist/Electron.app. Chạy "npm install" trên máy Mac trước.');
if (!fs.existsSync(path.join(ROOT, 'node_modules', '@img')) || !fs.readdirSync(path.join(ROOT, 'node_modules', '@img')).some(n => n.startsWith('sharp-darwin'))) {
    throw new Error('node_modules đang là bản của Windows. Xoá thư mục node_modules rồi chạy "npm install" trên máy Mac.');
}

fs.rmSync(OUT, { recursive: true, force: true });
fs.mkdirSync(STAGE, { recursive: true });

// 1. Electron runtime (ditto keeps the framework symlinks intact).
run('ditto', [ELECTRON_APP, BUNDLE]);
const RES = path.join(BUNDLE, 'Contents', 'Resources');
fs.rmSync(path.join(RES, 'default_app.asar'), { force: true });

// 2. App sources + runtime node_modules.
require('./packageApp').copyApp(path.join(RES, 'app'), { iconFiles: ['icon.ico', 'icon.png'] });

// 3. Icon: icon.png -> .icns, replacing Electron's (Info.plist already points to electron.icns).
const iconset = path.join(os.tmpdir(), `vidora-${Date.now()}.iconset`);
fs.mkdirSync(iconset);
for (const size of [16, 32, 128, 256, 512]) {
    run('sips', ['-z', String(size), String(size), path.join(ROOT, 'icon.png'), '--out', path.join(iconset, `icon_${size}x${size}.png`)]);
    run('sips', ['-z', String(size * 2), String(size * 2), path.join(ROOT, 'icon.png'), '--out', path.join(iconset, `icon_${size}x${size}@2x.png`)]);
}
run('iconutil', ['-c', 'icns', iconset, '-o', path.join(RES, 'electron.icns')]);
fs.rmSync(iconset, { recursive: true, force: true });

// 4. Name / version shown by Finder, the Dock and "About".
const plist = path.join(BUNDLE, 'Contents', 'Info.plist');
const setPlist = (key, value) => run('plutil', ['-replace', key, '-string', value, plist]);
setPlist('CFBundleName', 'Vidora Studio');
setPlist('CFBundleDisplayName', 'Vidora Studio');
setPlist('CFBundleIdentifier', 'com.vidora.studio');
setPlist('CFBundleShortVersionString', pkg.version);
setPlist('CFBundleVersion', pkg.version);

// 5. Ad hoc signature: required for Apple-chip Macs to run a modified app at all.
run('xattr', ['-cr', BUNDLE]);
run('codesign', ['--force', '--deep', '--sign', '-', BUNDLE]);
run('codesign', ['--verify', '--deep', BUNDLE]);

// 6. Guide + DMG with an "Applications" shortcut to drag the app onto.
const guide = [
    `Vidora Studio ${pkg.version} cho macOS (${arch === 'arm64' ? 'chip Apple M1-M4' : 'chip Intel'})`,
    '',
    '1. Keo "Vidora Studio" vao thu muc Applications.',
    '2. Can cai Google Chrome tren may.',
    '3. Mo Vidora Studio tu Launchpad / Applications.',
    '   Neu macOS bao "khong the xac minh nha phat trien" (khi copy app sang may Mac khac):',
    '   vao Cai dat he thong > Quyen rieng tu & Bao mat > keo xuong, bam "Van mo".',
    '   Hoac mo Terminal chay: xattr -dr com.apple.quarantine "/Applications/Vidora Studio.app"',
    '4. Du lieu (tai khoan, cookie, log) luu o ~/Library/Application Support/Vidora Studio.',
    '   Cai ban moi de len ban cu khong mat du lieu.',
    ''
].join('\n');
fs.writeFileSync(path.join(STAGE, 'HUONG_DAN_MAC.txt'), guide);
fs.symlinkSync('/Applications', path.join(STAGE, 'Applications'));
const dmg = path.join(OUT_ROOT, `VidoraStudio-${pkg.version}-mac-${arch}.dmg`);
fs.rmSync(dmg, { force: true });
run('hdiutil', ['create', '-volname', 'Vidora Studio', '-srcfolder', STAGE, '-ov', '-format', 'UDZO', dmg]);

// Keep only the newest Mac build in dist.
for (const name of fs.readdirSync(OUT_ROOT)) {
    if (/^VidoraStudio-.+-mac-.+\.dmg$/.test(name) && path.join(OUT_ROOT, name) !== dmg) fs.rmSync(path.join(OUT_ROOT, name), { force: true });
}
console.log(`Đã tạo:\n  ${BUNDLE}\n  ${dmg} (${(fs.statSync(dmg).size / 1048576).toFixed(0)} MB) <- file cài đặt cho Mac`);
