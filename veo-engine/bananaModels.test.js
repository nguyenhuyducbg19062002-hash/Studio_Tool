const test = require('node:test');
const assert = require('node:assert/strict');
const { buildImageRequest, resolveImageOptions, resolveImageModel } = require('./bananaModels');
const fixtures = require('./flowModelFixtures.json');
const durations = require('./public/videoDurations');

test('all Banana models and thinking levels match the sanitized November 10 captures', () => {
    for (const [model, fixture, thinkingLevel] of [
        ['banana-2-lite', 'HARBOR_SEAL'], ['banana-pro', 'GEM_PIX_2'],
        ['banana-2.1', 'BELUGA2', 'low'], ['banana-2.1', 'BELUGA3', 'medium'], ['banana-2.1', 'BELUGA4', 'high']
    ]) {
        const captured = fixtures[fixture];
        assert.deepEqual(buildImageRequest({ prompt: captured[1][0][8][0][0][0], aspectRatio: 2, seed: 123,
            projectId: 'project', captchaToken: 'captcha', requestId: 'request', workflowId: 'workflow', batchId: 'batch',
            imageModel: model, thinkingLevel }), captured);
    }
});

test('image aliases select the correct canonical model and invalid input never falls back', () => {
    for (const [alias, key] of [['banana-lite', 'HARBOR_SEAL'], ['HARBOR_SEAL', 'HARBOR_SEAL'],
        ['banana_2_lite', 'HARBOR_SEAL'], ['banana-2-pro', 'GEM_PIX_2'], ['GEM_PIX_2', 'GEM_PIX_2'],
        ['banana-2', 'BELUGA'], ['BELUGA', 'BELUGA'], ['nano-banana-2.1', 'BELUGA']]) {
        assert.equal(resolveImageModel(alias).imageModelKey, key);
    }
    assert.equal(resolveImageOptions().thinkingLevel, 'medium');
    assert.equal(resolveImageOptions('BELUGA', 'HIGH').thinkingLevel, 'high');
    for (const model of ['invalid-model', 'toString', 'constructor', '__proto__']) {
        assert.throws(() => resolveImageModel(model), e => e.code === 'INVALID_IMAGE_MODEL');
    }
    for (const level of ['invalid', '', null, 2, 'toString', 'constructor']) {
        assert.throws(() => resolveImageOptions('banana-2.1', level), e => e.code === 'INVALID_THINKING_LEVEL');
    }
});

test('Omi 1.2 accepts only 4/6/8/10/15s and source edit stays at 8s', () => {
    for (const alias of ['omi', 'omni', 'abra', 'omi-1.2', 'omni-1.2']) {
        for (const seconds of [4, 6, 8, 10, 15]) assert.equal(durations.plan(alias, seconds).nativeSeconds, seconds);
        assert.equal(durations.plan(alias, 8, true).seconds, 8);
        assert.throws(() => durations.plan(alias, 15, true), e => e.code === 'INVALID_VIDEO_DURATION');
    }
    for (const seconds of [2, 3, 5, 7, 9, 11, 12, 13, 14, 16, 3.5, 'bad']) {
        assert.throws(() => durations.plan('omi-1.2', seconds), e => e.code === 'INVALID_VIDEO_DURATION');
    }
});
