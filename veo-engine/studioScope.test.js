const test = require('node:test');
const assert = require('node:assert/strict');
const { validate } = require('./studioScope');
const accounts = { pro_one: { type: 'pro' }, ultra_one: { type: 'ultra' } };
const image = { prompt: 'A landscape', imageModel: 'banana-2.1', thinkingLevel: 'medium', aspectRatio: '16:9', count: 1 };
const video = { prompt: 'Camera moves', image: 'media-image', videoModel: 'veo_3_lite', videoDuration: 8 };
test('all source Banana models work for a selected Pro or Ultra', () => {
    for (const acc of Object.keys(accounts)) for (const imageModel of ['banana-2-lite', 'banana-pro', 'banana-2.1']) {
        const data = { ...image, imageModel }; if (imageModel !== 'banana-2.1') delete data.thinkingLevel;
        assert.doesNotThrow(() => validate('/generate-image-pro', data, acc, accounts));
    }
});
test('a concrete account is required, with no automatic fallback', () => {
    for (const acc of ['', 'missing', '__multi__', '__proto__']) assert.throws(() => validate('/generate-image-pro', image, acc, accounts), /tài khoản/);
});
test('only image-to-video and the requested video models are accepted', () => {
    assert.doesNotThrow(() => validate('/generate-video', video, 'pro_one', accounts));
    assert.throws(() => validate('/generate-video', { ...video, image: null }, 'pro_one', accounts), /ít nhất một ảnh/);
    for (const endpoint of ['/generate-extend', '/generate-vids', '/upscale-video']) assert.throws(() => validate(endpoint, video, 'pro_one', accounts), /Chỉ hỗ trợ/);
    assert.throws(() => validate('/generate-video', { ...video, videoModel: 'veo_experimental' }, 'pro_one', accounts), /Model video/);
    assert.throws(() => validate('/generate-video', { ...video, previousMediaId: 'old' }, 'pro_one', accounts), /chỉ hỗ trợ/);
});
test('zero credit requires Ultra and native duration contracts are preserved', () => {
    const zero = { ...video, videoModel: 'veo_3_1_t2v_lite_low_priority' };
    assert.throws(() => validate('/generate-video', zero, 'pro_one', accounts), /Ultra/);
    assert.doesNotThrow(() => validate('/generate-video', zero, 'ultra_one', accounts));
    assert.throws(() => validate('/generate-video', { ...zero, videoDuration: 4 }, 'ultra_one', accounts), /chỉ hỗ trợ 8s/);
    assert.throws(() => validate('/generate-video', { ...zero, videoDuration: 4, isStartEnd: true }, 'ultra_one', accounts), /Start\/End đã được bỏ/);
    assert.doesNotThrow(() => validate('/generate-video', { ...video, videoModel: 'omi-1.2', videoDuration: 15 }, 'pro_one', accounts));
    assert.throws(() => validate('/generate-video', { ...video, videoModel: 'omi-1.2', end_image: 'end', videoDuration: 15 }, 'pro_one', accounts), /Start\/End đã được bỏ/);
    assert.throws(() => validate('/generate-video', { ...video, mode: 'start-end' }, 'pro_one', accounts), /Start\/End đã được bỏ/);
    assert.doesNotThrow(() => validate('/generate-image-pro', { ...image, saveMode: 'auto' }, 'pro_one', accounts));
    assert.throws(() => validate('/generate-image-pro', { ...image, saveMode: 'invalid' }, 'pro_one', accounts), /Chế độ lưu/);
});
test('only original outputs are allowed; upscale cannot be requested through generation jobs', () => {
    assert.doesNotThrow(() => validate('/generate-image-pro', image, 'pro_one', accounts));
    assert.doesNotThrow(() => validate('/generate-video', { ...video, resolution: '720p' }, 'pro_one', accounts));
    for (const resolution of ['2K', '4K']) assert.throws(() => validate('/generate-image-pro', { ...image, resolution }, 'pro_one', accounts), error => error.code === 'UPSCALE_DISABLED');
    for (const resolution of ['1080p', '2K', '4K']) assert.throws(() => validate('/generate-video', { ...video, resolution }, 'pro_one', accounts), error => error.code === 'UPSCALE_DISABLED');
});
test('text-to-video uses all requested models without images and preserves Ultra/native duration limits', () => {
    const text = { prompt: 'Ocean at dawn', mode: 'text-to-video', resolution: '720p', videoDuration: 8 };
    for (const videoModel of ['veo_3_lite', 'omi-1.2']) assert.doesNotThrow(() => validate('/generate-video', { ...text, videoModel }, 'pro_one', accounts));
    const zero = { ...text, videoModel: 'veo_3_1_t2v_lite_low_priority', videoDuration: 4 };
    assert.doesNotThrow(() => validate('/generate-video', zero, 'ultra_one', accounts));
    assert.throws(() => validate('/generate-video', zero, 'pro_one', accounts), error => error.code === 'ULTRA_REQUIRED');
    assert.doesNotThrow(() => validate('/generate-video', { ...text, videoModel: 'omi-1.2', videoDuration: 15 }, 'pro_one', accounts));
    assert.throws(() => validate('/generate-video', { ...text, videoModel: 'veo_3_lite', videoDuration: 4 }, 'pro_one', accounts), /Chưa xác minh/);
    for (const images of [{ image: 'image' }, { image_paths: ['a.png'] }, { image_b64s: ['image'] }, { referenceImageIds: ['image'] }]) assert.throws(() => validate('/generate-video', { ...text, videoModel: 'veo_3_lite', ...images }, 'pro_one', accounts), error => error.code === 'INVALID_VIDEO_INPUT');
});
test('script scene length rounds up to the model\'s native lengths', () => {
    const d = require('./public/videoDurations');
    assert.deepEqual([3, 4, 5, 7, 9, 10, 11, 13, 15, 20].map(s => d.fit('omi-1.2', s).seconds), [4, 4, 6, 8, 10, 10, 15, 15, 15, 15]);
    assert.equal(d.fit('omi-1.2', 20).capped, true); assert.equal(d.fit('omi-1.2', 9).capped, false);
    assert.deepEqual([3, 5, 9].map(s => d.fit('veo_3_1_t2v_lite_low_priority', s, { textVideo: true }).seconds), [4, 6, 8]);
    assert.deepEqual([3, 15].map(s => d.fit('veo_3_1_t2v_lite_low_priority', s).seconds), [8, 8], 'Veo 0 credit image-to-video is 8s only');
    assert.deepEqual([3, 15].map(s => d.fit('veo_3_lite', s, { textVideo: true }).seconds), [8, 8]);
    assert.equal(d.fit('omi-1.2', null).seconds, 8); assert.equal(d.fit('omi-1.2', '').seconds, 8);
    for (const s of [3, 9, 13, 20]) d.plan('omi-1.2', d.fit('omi-1.2', s).seconds, false, { hasImages: true });
});
