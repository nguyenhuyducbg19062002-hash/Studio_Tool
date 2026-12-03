// Upscale: network_tab_1221283093_1793762350136.json.
// Start-End: network_tab_1221283197_1793766557737.json.
// Start only (eb1hJf, 6s): network_tab_1221284068_1793953517010.json.
const context = (projectId, captchaToken) => [null, 22, null, null, null, projectId, null, null, null, null, [captchaToken, 1]];
function startEndModel(seconds, lowPriority) {
    if (!lowPriority) return 'veo_3_1_interpolation_lite';
    return seconds === 8 ? 'veo_3_1_interpolation_lite_low_priority' : `veo_3_1_i2v_s_lite_${seconds}s_fl_low_priority`;
}
function startOnlyModel(seconds, lowPriority) {
    if (!lowPriority) return 'veo_3_1_i2v_lite';
    return seconds === 8 ? 'veo_3_1_i2v_lite_low_priority' : `veo_3_1_i2v_s_lite_${seconds}s_low_priority`;
}
function omiFrameModel(seconds, hasEnd) {
    return `macaron_cookie_i2v_${hasEnd ? 'fl_' : ''}${seconds}s`;
}
function centerCrop(width, height, aspectRatio) {
    if (!(width > 0 && height > 0)) throw Object.assign(new Error('Không đọc được kích thước ảnh Start-End'), { code: 'INVALID_START_END_IMAGE_METADATA', permanent: true });
    const target = /PORTRAIT|9:16/i.test(String(aspectRatio)) ? 9 / 16 : 16 / 9;
    const source = width / height;
    if (source > target) {
        const inset = (1 - target / source) / 2;
        return [null, inset, 1, 1 - inset];
    }
    const inset = (1 - source / target) / 2;
    return [inset || null, 0, 1 - inset, 1];
}
function startEnd({ prompt, modelKey, aspectRatio, startId, endId, startCrop, endCrop, requestId, workflowId, projectId, captchaToken, batchId }) {
    const frame = (id, crop) => [null, id, null, null, null, crop];
    return [
        [[[null, null, [[[prompt]]]], modelKey, aspectRatio, null, frame(startId, startCrop), frame(endId, endCrop), [null, null, null, null, requestId, workflowId]]],
        context(projectId, captchaToken), [batchId, 2]
    ];
}
function startOnly({ prompt, modelKey, aspectRatio, startId, startCrop, requestId, workflowId, projectId, captchaToken, batchId }) {
    return [
        [[[null, null, [[[prompt]]]], modelKey, aspectRatio, null, [null, startId, null, null, null, startCrop], [null, null, null, null, requestId, workflowId]]],
        context(projectId, captchaToken), [batchId, 2]
    ];
}
function imageUpscale({ mediaId, resolution, projectId, captchaToken }) {
    return [mediaId, resolution === '4K' ? 2 : 1, context(projectId, captchaToken)];
}
function videoUpscale({ mediaId, assetId, aspectRatio, projectId, captchaToken, requestId, batchId }) {
    const item = Array(32).fill(null);
    item[0] = [null, mediaId];
    item[2] = /PORTRAIT|9:16/i.test(String(aspectRatio)) ? 1 : 2;
    item[4] = [null, assetId, null, null, requestId];
    item[6] = 2; // VIDEO_RESOLUTION_1080P
    item[31] = 'veo_3_1_upsampler_1080p';
    return [[item], context(projectId, captchaToken), [batchId]];
}
function videoId(result) {
    return result?.[3]?.[0]?.[0] || result?.[2]?.[0]?.[0] || null;
}
module.exports = { imageUpscale, videoUpscale, videoId, startEndModel, startOnlyModel, omiFrameModel, centerCrop, startEnd, startOnly };
