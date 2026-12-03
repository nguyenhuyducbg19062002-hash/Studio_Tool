const fs = require('fs');
const { spawnSync } = require('child_process');
const manifest = require('./package.json');
for (const dependency of Object.keys(manifest.dependencies)) {
    require(dependency);
    console.log('[OK] ' + dependency);
}
const electron = require('electron');
if (!fs.existsSync(electron)) throw new Error('Khong tim thay electron.exe');
console.log('[OK] Electron binary');
const ffmpeg = require('ffmpeg-static');
if (!ffmpeg || !fs.existsSync(ffmpeg)) throw new Error('Khong tim thay FFmpeg');
const result = spawnSync(ffmpeg, ['-version'], { windowsHide: true, encoding: 'utf8', timeout: 15000 });
if (result.error || result.status !== 0) throw new Error('FFmpeg khong chay duoc: ' + (result.error?.message || result.stderr));
console.log('[OK] FFmpeg binary');
require('./zstdPolyfill');
require('sharp')({ create: { width: 1, height: 1, channels: 3, background: '#000' } })
    .png().toBuffer().then(async () => {
        console.log('[OK] Sharp image processing');
        try {
            const m = await import('camoufox');
            const list = m.listInstalled ? m.listInstalled() : [];
            if (list.length > 0) {
                console.log('[OK] Camoufox Anti-Detect browser: ' + list[0].version?.fullString);
            }
        } catch (_) {}
    })
    .catch(error => { console.error(error.message); process.exitCode = 1; });
