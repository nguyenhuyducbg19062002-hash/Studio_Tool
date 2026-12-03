const sharp = require('sharp');
function invalidImage(message) {
    const error = new Error('INVALID_IMAGE_INPUT: ' + message);
    error.code = 'INVALID_IMAGE_INPUT';
    error.permanent = true;
    return error;
}
async function processImageForUpload(input) {
    try {
        if (typeof input !== 'string' || !input.trim()) throw invalidImage('Ảnh cần chuỗi base64 hoặc data:image/...;base64,...');
        let base64 = input.trim();
        if (/^data:/i.test(base64)) {
            const match = /^data:image\/[a-z0-9.+-]+;base64,([\s\S]+)$/i.exec(base64);
            if (!match) throw invalidImage('Dữ liệu tham chiếu không phải ảnh base64. Video phải gửi trong trường video, không gửi trong images.');
            base64 = match[1];
        }
        base64 = base64.replace(/\s/g, '');
        if (!/^[a-z0-9+/]+={0,2}$/i.test(base64) || base64.length % 4 === 1) throw invalidImage('Base64 ảnh không hợp lệ. Không dùng URL, đường dẫn hoặc Media ID làm base64.');
        const buffer = Buffer.from(base64, 'base64');
        if (!buffer.length) throw invalidImage('Ảnh rỗng');
        const metadata = await sharp(buffer).metadata();
        if (!metadata.width || !metadata.height) throw invalidImage('Không đọc được kích thước ảnh');
        const processed = await sharp(buffer).rotate()
            .resize({ width: 1280, height: 1280, fit: 'inside', withoutEnlargement: true })
            .flatten({ background: { r: 255, g: 255, b: 255 } })
            .jpeg({ quality: 90 }).toBuffer();
        return processed.toString('base64');
    } catch (error) {
        if (error.code === 'INVALID_IMAGE_INPUT') throw error;
        throw invalidImage('Không giải mã được ảnh: tệp hỏng hoặc định dạng chưa hỗ trợ. Hãy xuất ảnh sang PNG/JPEG/WebP rồi chọn lại.');
    }
}
module.exports = { processImageForUpload, invalidImage };
