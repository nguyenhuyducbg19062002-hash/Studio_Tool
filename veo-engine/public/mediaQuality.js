(function (root) {
    function normalize(kind, value, upscale = false) {
        const image = kind === 'image';
        const fallback = upscale ? (image ? '2K' : '1080p') : (image ? '1080p' : '720p');
        const key = String(value ?? fallback).trim().toLowerCase();
        const aliases = { '720': '720p', '720p': '720p', '1080': '1080p', '1080p': '1080p', '2k': '2K', '2048': '2K', '4k': '4K', '4096': '4K' };
        const resolution = aliases[key];
        const allowed = image ? (upscale ? ['2K', '4K'] : ['1080p', '2K', '4K']) : (upscale ? ['1080p'] : ['720p', '1080p']);
        if (!allowed.includes(resolution)) throw Object.assign(new Error(`Chất lượng ${image ? 'ảnh' : 'video'} phải là ${allowed.join(', ')}`), { code: 'INVALID_RESOLUTION', permanent: true, httpStatus: 400 });
        return resolution;
    }
    const api = { normalize };
    if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.mediaQuality = api;
})(typeof window === 'undefined' ? this : window);
