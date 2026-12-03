const fs = require('fs');
const path = require('path');
const { randomUUID } = require('crypto');
const { pipeline } = require('stream/promises');
const axios = require('axios');

function safeName(value) { return String(value || '').replace(/[\\/:*?"<>|\x00-\x1f]/g, '_').trim().slice(0, 100); }
// "007.mp4" (or "007_2.mp4" when one prompt produced several results), so
// downloaded files sort in film order for editing. Numbers are zero-padded to 3 digits.
function segmentName(segment, index = 0, total = 1) {
    const value = String(segment ?? '').trim();
    if (!value) return '';
    const number = /^\d+$/.test(value) ? value.padStart(3, '0') : safeName(value);
    return `${number}${total > 1 ? `_${index + 1}` : ''}`;
}
// Windows: antivirus / indexer / Explorer thumbnailer / our own folder watcher can hold the fresh
// file for a moment, so the rename fails with EPERM / EBUSY / EACCES. Retry for a few seconds and,
// as a last resort, copy the bytes over the reserved file instead of throwing a finished video away.
const LOCKED = new Set(['EPERM', 'EBUSY', 'EACCES']);
async function moveIntoPlace(temporary, target, attempts = 12) {
    for (let i = 0; ; i++) {
        try { return await fs.promises.rename(temporary, target); } catch (error) {
            if (!LOCKED.has(error.code)) throw error;
            if (i >= attempts - 1) {
                await fs.promises.copyFile(temporary, target);
                await fs.promises.rm(temporary, { force: true }).catch(() => {});
                return;
            }
            await new Promise(resolve => setTimeout(resolve, 100 * (i + 1)));
        }
    }
}
// folder: exact destination (project mode: <project>/Videos or <project>/Ảnh chờ duyệt);
// otherwise <directory>/Videos or <directory>/Images.
async function save({ url, account, type = 'image', stt, segment, index = 0, total = 1, directory, folder: exactFolder }) {
    const utils = require('./utils');
    if (typeof url !== 'string' || !url) throw new Error('Không có URL để lưu.');
    const video = type.includes('video');
    const folder = exactFolder ? path.resolve(exactFolder) : path.resolve(directory || utils.getSettings().save_path || utils.DEFAULT_DOWNLOAD_DIR, video ? 'Videos' : 'Images');
    await fs.promises.mkdir(folder, { recursive: true });
    const base = segmentName(segment, index, total) || [safeName(account), safeName(stt) || `media_${Date.now()}`].filter(Boolean).join('_');
    const dataType = /^data:image\/(png|webp|jpe?g);/.exec(url);
    const ext = video ? 'mp4' : dataType ? dataType[1].replace('jpeg', 'jpg') : 'jpg';
    let target, temporary, response, reserved = false;
    try {
        // Reserve a unique destination so parallel automatic/manual saves cannot overwrite.
        for (let index = 0; ; index++) {
            target = path.join(folder, `${base}${index ? `_(${index})` : ''}.${ext}`);
            try { const handle = await fs.promises.open(target, 'wx'); reserved = true; await handle.close(); break; }
            catch (error) { if (error.code !== 'EEXIST') throw error; }
        }
        temporary = `${target}.${randomUUID()}.part`;
        if (url.startsWith('data:')) {
            const match = /^data:(?:image\/[\w.+-]+|video\/[\w.+-]+);base64,([\s\S]+)$/.exec(url);
            if (!match) throw new Error('Dữ liệu media không hợp lệ.');
            await fs.promises.writeFile(temporary, Buffer.from(match[1], 'base64'));
        } else if (url.startsWith('/video-file?')) {
            const source = new URL(url, 'http://localhost').searchParams.get('path');
            if (!source) throw new Error('Thiếu đường dẫn file nguồn.');
            await fs.promises.copyFile(source, temporary);
        } else {
            if (/^\/?video-proxy\?/.test(url)) url = new URL(url, 'http://localhost').searchParams.get('url');
            const parsed = new URL(url);
            if (parsed.protocol !== 'https:') throw new Error('URL media cần dùng HTTPS.');
            const headers = { ...utils.COMMON_HEADERS };
            const publicAsset = /(^|\.)(storage\.googleapis\.com|flow-content\.google)$/.test(parsed.hostname) || parsed.searchParams.has('Signature');
            const token = utils.getToken(account);
            if (token && !publicAsset) headers.Authorization = `Bearer ${token}`;
            response = await axios.get(url, { headers, responseType: 'stream', timeout: 60000 });
            if (/text\/html|application\/json/.test(response.headers['content-type'] || '')) throw new Error('Máy chủ trả trang lỗi thay vì ảnh / video.');
            await pipeline(response.data, fs.createWriteStream(temporary));
        }
        if (!(await fs.promises.stat(temporary)).size) throw new Error('File media tải về rỗng.');
        await moveIntoPlace(temporary, target);
        return { success: true, filename: path.basename(target), path: target };
    } catch (error) {
        response?.data?.destroy();
        if (temporary) await fs.promises.rm(temporary, { force: true }).catch(() => {});
        if (reserved) await fs.promises.rm(target, { force: true }).catch(() => {});
        throw error;
    }
}
async function autoSave(result, options) {
    if (result?.success === false || !result?.media) return result;
    const items = Array.isArray(result.media) ? result.media : [result.media];
    for (let index = 0; index < items.length; index++) {
        const media = items[index];
        if (media.savedPath) continue;
        try {
            const saved = await module.exports.save({ ...options, url: media.downloadUrl || media.url, stt: `${options.id}_${index + 1}`, index, total: items.length });
            media.savedPath = saved.path;
            delete media.saveError;
            require('./utils').logDebug(`[SAVE][${options.account}] Tự động lưu thành công: ${saved.filename}`);
        } catch (error) {
            media.saveError = require('./adminDebug').redact(error.message);
            require('./utils').logDebug(`[SAVE][${options.account}] Lỗi tự động lưu: ${media.saveError}`);
        }
    }
    return result;
}
module.exports = { save, autoSave, segmentName, moveIntoPlace };
