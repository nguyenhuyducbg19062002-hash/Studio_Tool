const quality = require('./public/mediaQuality');
async function finish(result, kind, resolution, upscale) {
    resolution = quality.normalize(kind, resolution);
    const base = kind === 'image' ? '1080p' : '720p';
    const items = Array.isArray(result.media) ? result.media : [result.media];
    const media = [];
    for (const item of items) {
        if (resolution === base) { media.push({ ...item, resolution }); continue; }
        const upgraded = await upscale(item, resolution);
        if (!upgraded.success || !upgraded.media?.downloadUrl) throw new Error('Upscale không trả về file tải xuống');
        media.push({ ...item, ...upgraded.media, sourceMediaId: item.mediaGenerationId });
    }
    return { ...result, media: Array.isArray(result.media) ? media : media[0] };
}
module.exports = { finish };
