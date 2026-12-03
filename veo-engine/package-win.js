// Builds a portable Windows folder + zip: dist/VidoraStudio-win32-x64/VidoraStudio.exe
// Usage: node package-win.js
// Only whitelisted source files are copied, so data/ (accounts, cookies, Chrome
// profiles, API key), cookie.txt, logs and downloads never end up in the package.
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const ROOT = __dirname;
const pkg = require('./package.json');
const OUT_ROOT = path.join(ROOT, 'dist');
const OUT = path.join(OUT_ROOT, 'VidoraStudio-win32-x64');
const APP = path.join(OUT, 'resources', 'app');
const ELECTRON_DIST = path.join(ROOT, 'node_modules', 'electron', 'dist');
// Build-time or dev-only modules not needed at runtime.

if (!fs.existsSync(path.join(ELECTRON_DIST, 'electron.exe'))) throw new Error('Thiếu node_modules/electron/dist/electron.exe. Cài Electron trước khi đóng gói.');
fs.mkdirSync(OUT_ROOT, { recursive: true });
// Someone may have run the app straight from dist and added accounts. Never delete that:
// move data / downloads aside (outside the build, so they are not shipped) before rebuilding.
for (const name of ['data', '__DOWNLOADS__']) {
    const source = path.join(APP, name);
    if (fs.existsSync(source) && fs.readdirSync(source).length) {
        const backup = path.join(OUT_ROOT, `backup-${name}-${new Date().toISOString().replace(/[:.]/g, '-')}`);
        fs.renameSync(source, backup);
        console.warn(`Đã chuyển ${source} sang ${backup} (không đóng gói vào bản gửi đi).`);
    }
}
fs.rmSync(OUT, { recursive: true, force: true });

// 1. Electron runtime, renamed.
fs.cpSync(ELECTRON_DIST, OUT, { recursive: true });
fs.renameSync(path.join(OUT, 'electron.exe'), path.join(OUT, 'VidoraStudio.exe'));
fs.rmSync(path.join(OUT, 'resources', 'default_app.asar'), { force: true });
// Vidora icon + name in the exe itself (Explorer, taskbar, Alt+Tab), via rcedit (dev dependency).
const RCEDIT = path.join(ROOT, 'node_modules', 'rcedit', 'bin', 'rcedit-x64.exe');
if (fs.existsSync(RCEDIT)) {
    execFileSync(RCEDIT, [path.join(OUT, 'VidoraStudio.exe'), '--set-icon', path.join(ROOT, 'icon.ico'),
        '--set-version-string', 'ProductName', 'Vidora Studio', '--set-version-string', 'FileDescription', 'Vidora Studio',
        '--set-version-string', 'OriginalFilename', 'VidoraStudio.exe', '--set-version-string', 'InternalName', 'VidoraStudio',
        '--set-file-version', pkg.version, '--set-product-version', pkg.version], { stdio: 'inherit' });
} else console.warn('Không có rcedit: exe giữ icon Electron mặc định (chạy npm install để có rcedit).');

// 2-3. App sources (whitelist) + runtime node_modules, shared with package-mac.js.
require('./packageApp').copyApp(APP, { iconFiles: ['icon.ico'] });

// 4. Short guide next to the exe.
fs.writeFileSync(path.join(OUT, 'HUONG_DAN.txt'), [
    `Vidora Studio ${pkg.version} - ban test`,
    '',
    '1. Giai nen ca thu muc ra noi co quyen ghi (Desktop, o D...). Khong dat trong C:\\Program Files.',
    '2. Can cai Google Chrome tren may.',
    '3. Mo VidoraStudio.exe. Lan dau mo, app tu tao bieu tuong "Vidora Studio" ngoai man hinh Desktop;',
    '   tu lan sau bam bieu tuong do de mo app. App chi chay 1 ban: bam lai se hien cua so dang mo.',
    '   Lo xoa bieu tuong: chay TAO_SHORTCUT.bat de tao lai. Doi cho thu muc app: mo exe 1 lan, bieu tuong tu cap nhat.',
    '4. Vao "Profile & tai khoan" de them tai khoan Pro / Ultra, dang nhap Chrome hoac dan cookie.',
    '',
    'Du lieu (tai khoan, cookie, log) luu trong resources\\app\\data cua thu muc nay.',
    'Khi gui lai ban khac cho nguoi khac, KHONG gui kem thu muc data.',
    ''
].join('\r\n'));

// Full PDF guide (docs/) next to the exe: the installer copies it into the app folder too.
const GUIDE = path.join(ROOT, 'docs', 'HuongDan-VidoraStudio.pdf');
if (fs.existsSync(GUIDE)) fs.copyFileSync(GUIDE, path.join(OUT, path.basename(GUIDE)));
else console.warn('Không thấy docs/HuongDan-VidoraStudio.pdf: bản đóng gói không kèm hướng dẫn PDF.');

// Recreates the desktop icon if the user deleted it.
fs.writeFileSync(path.join(OUT, 'TAO_SHORTCUT.bat'), ['@echo off', 'cd /d "%~dp0"', 'start "" "%~dp0VidoraStudio.exe" --create-shortcut', ''].join(String.fromCharCode(13, 10)));

// 5. Zip with Windows' bundled bsdtar.
const zip = path.join(OUT_ROOT, `VidoraStudio-${pkg.version}-win-x64.zip`);
fs.rmSync(zip, { force: true });
execFileSync(path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe'), ['-a', '-c', '-f', zip, '-C', OUT_ROOT, path.basename(OUT)], { stdio: 'inherit' });
console.log(`Đã tạo:\n  ${OUT}\\VidoraStudio.exe\n  ${zip} (${(fs.statSync(zip).size / 1048576).toFixed(0)} MB)`);

// 6. Installer (VidoraStudio-Setup-x.y.z.exe) with Inno Setup from the innosetup-compiler dev dependency.
const ISCC = path.join(ROOT, 'node_modules', 'innosetup-compiler', 'bin', 'ISCC.exe');
if (fs.existsSync(ISCC)) {
    const setup = path.join(OUT_ROOT, `VidoraStudio-Setup-${pkg.version}.exe`);
    fs.rmSync(setup, { force: true });
    execFileSync(ISCC, ['/Q', `/DAppVersion=${pkg.version}`, `/DSrcDir=${OUT}`, path.join(ROOT, 'installer.iss')], { stdio: 'inherit' });
    console.log(`  ${setup} (${(fs.statSync(setup).size / 1048576).toFixed(0)} MB) <- file cài đặt gửi cho người dùng`);
} else console.warn('Không có innosetup-compiler: bỏ qua bước tạo file cài đặt (chạy npm install để có).');

// 7. Ready-to-send folder: dist/Gui-cho-nguoi-dung = file cài đặt + hướng dẫn PDF + ghi chú ngắn, kèm 1 file zip.
const setupExe = path.join(OUT_ROOT, `VidoraStudio-Setup-${pkg.version}.exe`);
if (fs.existsSync(setupExe)) {
    const SEND = path.join(OUT_ROOT, 'Gui-cho-nguoi-dung');
    fs.rmSync(SEND, { recursive: true, force: true });
    fs.mkdirSync(SEND);
    fs.copyFileSync(setupExe, path.join(SEND, path.basename(setupExe)));
    if (fs.existsSync(GUIDE)) fs.copyFileSync(GUIDE, path.join(SEND, path.basename(GUIDE)));
    fs.writeFileSync(path.join(SEND, 'DOC-TRUOC.txt'), '﻿' + [
        `Vidora Studio ${pkg.version}`,
        '',
        `1. Bấm đúp ${path.basename(setupExe)} để cài (Windows hiện "Windows protected your PC" thì bấm More info > Run anyway).`,
        '2. Cần có Google Chrome trên máy.',
        '3. Cài xong, mở "Vidora Studio" ở Desktop hoặc Start Menu.',
        '4. Đọc HuongDan-VidoraStudio.pdf: thêm tài khoản, chuẩn bị thư mục dự án, chạy hàng loạt, xử lý lỗi.',
        '   (Sau khi cài, file PDF này cũng nằm trong thư mục cài đặt của app.)',
        ''
    ].join('\r\n'));
    const sendZip = path.join(OUT_ROOT, `VidoraStudio-${pkg.version}-Gui-cho-nguoi-dung.zip`);
    fs.rmSync(sendZip, { force: true });
    execFileSync(path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe'), ['-a', '-c', '-f', sendZip, '-C', OUT_ROOT, path.basename(SEND)], { stdio: 'inherit' });
    console.log(`  ${SEND}\\ (file cài + hướng dẫn PDF)\n  ${sendZip} (${(fs.statSync(sendZip).size / 1048576).toFixed(0)} MB) <- gửi file này cho người dùng`);
}
