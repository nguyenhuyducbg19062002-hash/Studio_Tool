const fs = require('fs');
function invalidVideo(message) {
    const error = new Error('INVALID_VIDEO_INPUT: ' + message);
    error.code = 'INVALID_VIDEO_INPUT'; error.permanent = true;
    return error;
}
function videoMime(buffer) {
    if (buffer.length >= 12 && buffer.toString('ascii', 4, 8) === 'ftyp') return 'video/mp4';
    if (buffer.length >= 4 && buffer.readUInt32BE(0) === 0x1a45dfa3) return 'video/webm';
    throw invalidVideo('Video cần tệp MP4/WebM hợp lệ; không dùng ảnh, URL hoặc Media ID làm base64.');
}
function readVideoInput(input) {
    let buffer;
    if (Buffer.isBuffer(input)) buffer = input;
    else {
        if (typeof input !== 'string' || !input.trim()) throw invalidVideo('Thiếu dữ liệu video');
        let value = input.trim();
        if (value.length < 32768 && !value.startsWith('data:') && fs.existsSync(value)) buffer = fs.readFileSync(value);
        else {
            if (value.startsWith('data:')) {
                const match = /^data:video\/[a-z0-9.+-]+;base64,([\s\S]+)$/i.exec(value);
                if (!match) throw invalidVideo('Video cần data:video/...;base64,...');
                value = match[1];
            }
            value = value.replace(/\s/g, '');
            if (!/^[a-z0-9+/]+={0,2}$/i.test(value) || value.length % 4 === 1) throw invalidVideo('Base64 video không hợp lệ');
            buffer = Buffer.from(value, 'base64');
        }
    }
    videoMime(buffer);
    return buffer;
}
module.exports = { readVideoInput, videoMime, invalidVideo };
