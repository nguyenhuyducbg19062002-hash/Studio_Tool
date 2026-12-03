const { resolveImageOptions } = require('./bananaModels');
const VIDEO_MODELS = ['veo_3_lite', 'veo_3_1_t2v_lite_low_priority', 'omi-1.2'];
function validate(endpoint, data, acc, accounts) {
    const fail = (message, code = 'INVALID_STUDIO_REQUEST') => { throw Object.assign(new Error(message), { code, httpStatus: 400 }); };
    if (!['/generate-image-pro', '/generate-video'].includes(endpoint)) fail('Chỉ hỗ trợ tạo ảnh Banana, image-to-video và text-to-video.', 'UNSUPPORTED_FEATURE');
    const names = Array.isArray(acc) ? acc : [acc];
    if (!names.length) fail('Hãy chọn một tài khoản Pro hoặc Ultra cụ thể.', 'INVALID_ACCOUNT');
    for (const name of names) {
        const p = typeof name === 'string' && Object.hasOwn(accounts, name) ? accounts[name] : null;
        if (!p || !['pro', 'ultra'].includes(p.type)) fail(names.length > 1 ? `Tài khoản ${name} không phải Pro / Ultra hợp lệ.` : 'Hãy chọn một tài khoản Pro hoặc Ultra cụ thể.', 'INVALID_ACCOUNT');
    }
    const profile = names.some(name => accounts[name].type !== 'ultra') ? { type: 'pro' } : { type: 'ultra' };
    if (typeof data.prompt !== 'string' || !data.prompt.trim()) fail('Chưa nhập prompt.');
    if (data.count !== undefined && (!Number.isInteger(data.count) || data.count < 1 || data.count > 4)) fail('Số kết quả mỗi tác vụ phải từ 1 đến 4.');
    if (data.saveMode !== undefined && !['auto', 'manual'].includes(data.saveMode)) fail('Chế độ lưu không hợp lệ.');
    if (data.resolution !== undefined) {
        const native = endpoint === '/generate-image-pro' ? ['native', 'original', '1080p'] : ['native', 'original', '720p'];
        if (!native.includes(String(data.resolution).toLowerCase())) fail('Chỉ lấy file gốc: video 720p, ảnh gốc Banana. Không hỗ trợ upscale.', 'UPSCALE_DISABLED');
    }
    if (endpoint === '/generate-image-pro') {
        resolveImageOptions(data.imageModel, data.thinkingLevel);
        if (data.referenceImageIds !== undefined && (!Array.isArray(data.referenceImageIds) || data.referenceImageIds.some(id => typeof id !== 'string' || !id.trim()))) fail('Danh sách ảnh tham chiếu không hợp lệ.');
        if (data.referencePaths?.length) fail('Thư mục ảnh tham chiếu chỉ dùng cho Image to Video.', 'INVALID_IMAGE_INPUT');
    } else {
        if (!VIDEO_MODELS.includes(data.videoModel)) fail('Model video không được hỗ trợ.', 'INVALID_VIDEO_MODEL');
        if ((data.relaxed || /low_priority/.test(data.videoModel)) && profile.type !== 'ultra') fail(names.length > 1 ? 'Veo 0 credit chỉ dùng tài khoản Ultra; bỏ chọn các tài khoản Pro.' : 'Veo 0 credit chỉ dùng tài khoản Ultra.', 'ULTRA_REQUIRED');
        if (data.previousMediaId || data.video || data.video_path || data.videoMediaId) fail('Bản này chỉ hỗ trợ image-to-video và text-to-video.', 'UNSUPPORTED_FEATURE');
        if (data.isStartEnd || data.end_image || data.end_image_path || data.mode && !['image-to-video', 'text-to-video'].includes(data.mode)) fail('Start/End đã được bỏ; chọn image-to-video hoặc text-to-video.', 'UNSUPPORTED_FEATURE');
        const textVideo = data.mode === 'text-to-video';
        // Images may arrive as media IDs, as reference file paths (uploaded per account once the
        // queue picks one) or as IDs pre-uploaded to every account of the run.
        const perAccount = data.imagesByAccount && typeof data.imagesByAccount === 'object' ? Object.values(data.imagesByAccount) : [];
        if (perAccount.some(ids => !Array.isArray(ids) || ids.some(id => typeof id !== 'string' || !id))) fail('Danh sách ảnh theo tài khoản không hợp lệ.');
        if (data.referencePaths !== undefined && (!Array.isArray(data.referencePaths) || data.referencePaths.some(p => typeof p !== 'string' || !p))) fail('Danh sách ảnh tham chiếu không hợp lệ.');
        const extra = Math.max(data.referencePaths?.length || 0, ...perAccount.map(ids => ids.length), 0);
        const hasImages = !!(data.image || data.image_path || data.image_paths?.length || data.image_b64s?.length || extra);
        if (!textVideo && !hasImages) fail('Image-to-video cần ít nhất một ảnh đầu vào.', 'IMAGE_REQUIRED');
        if (textVideo && (hasImages || data.referenceImageIds?.length || data.images?.length)) fail('Text-to-video chỉ dùng prompt, không gửi ảnh tham chiếu.', 'INVALID_VIDEO_INPUT');
        const durations = require('./public/videoDurations'), imageCount = (data.image ? 1 : 0) + (data.image_path ? 1 : 0) + (data.image_paths?.length || 0) + (data.image_b64s?.length || 0) + extra;
        if (imageCount > durations.maxImages(data.videoModel)) fail(`${durations.isOmi(data.videoModel) ? 'Omi' : 'Veo'} dùng tối đa ${durations.maxImages(data.videoModel)} ảnh thành phần mỗi video (đang gửi ${imageCount}).`, 'TOO_MANY_IMAGES');
        require('./public/videoDurations').plan(data.videoModel, data.videoDuration, false, { relaxed: data.relaxed, hasImages });
    }
}
function middleware(getAccounts) {
    return (req, res, next) => {
        const nested = req.path === '/api/generation-jobs' && req.method === 'POST';
        if (!nested && !/^\/(generate-|upscale-)/.test(req.path)) return next();
        try {
            const list = nested && Array.isArray(req.body?.accounts) && req.body.accounts.length ? req.body.accounts : null;
            validate(nested ? req.body?.endpoint : req.path, (nested ? req.body?.data : req.body) || {}, list || (nested ? req.body?.acc : req.query.acc), getAccounts());
            next();
        } catch (error) { res.status(error.httpStatus || 400).json({ success: false, error: error.message, errorCode: error.code }); }
    };
}
module.exports = { middleware, validate, VIDEO_MODELS };
