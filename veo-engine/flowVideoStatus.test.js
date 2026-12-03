const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs'), path = require('node:path'), vm = require('node:vm');
const { checkVideoFailure } = require('./flowVideoStatus');
const flowError = require('./flowError');
const trace = require('./jobDiagnostics');
const fixtures = require('./flowVideoStatusFixtures.json');
const statusAt = index => fixtures.cases[index];
const videoIdAt = index => statusAt(index)[2][0][0];
function rejectionAt(index) {
    try { checkVideoFailure(statusAt(index), videoIdAt(index)); }
    catch (error) { return error; }
    assert.fail('Expected captured video failure');
}

test('both captured failures identify an input-image IP rejection and keep the Google evidence', () => {
    for (const index of [67, 93]) {
        const error = rejectionAt(index);
        assert.equal(error.code, 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED');
        assert.equal(error.googleResponse.publicCode, 'PUBLIC_ERROR_IP_INPUT_IMAGE');
        assert.equal(error.googleResponse.reason, 'IP_PROHIBITED');
        assert.equal(error.googleResponse.rpc, 'jwpduf');
        assert.equal(error.permanent, true);
        assert.equal(error.retryable, false);
        assert.match(error.message, /ảnh đầu vào.*sở hữu trí tuệ.*chọn ảnh khác/);
        assert.equal(flowError.kind(error), 'input-image-policy');
        assert.equal(trace.category(error.message), 'input-image-policy');
    }
});

test('pending, successful and unrelated video statuses are not reported as failures', () => {
    for (const index of [57, 84, 149]) assert.doesNotThrow(() => checkVideoFailure(statusAt(index), videoIdAt(index)));
    assert.doesNotThrow(() => checkVideoFailure(statusAt(67), 'another-video'));
    const unsafe = [null, null, [['video', null, null, null, null, [null, null, null, null, null, null, null, null, [4, [3, 'PUBLIC_ERROR_UNSAFE_GENERATION'], ['UNSAFE']]]]]];
    assert.throws(() => checkVideoFailure(unsafe, 'video'), error => error.code === 'FLOW_VIDEO_POLICY_REJECTED');
});

test('polling records the failed result and retryRequest never submits the same rejected image again', async () => {
    const source = fs.readFileSync(path.join(__dirname, 'logic.js'), 'utf8');
    const begin = source.indexOf('async function pollFlowVideo('), end = source.indexOf('async function _generateVideoCore(', begin);
    let polls = 0, attempts = 0;
    const context = { Date, checkStop() {}, logDebug() {}, sleep: async () => {}, checkVideoFailure, require,
        executeFlowRpc: async (account, rpc) => { if (rpc === 'jwpduf') { polls++; return statusAt(67); } return []; } };
    const poll = vm.runInNewContext(source.slice(begin, end) + '\npollFlowVideo', context);
    const retryBegin = source.indexOf('async function retryRequest('), retryEnd = source.indexOf('module.exports = {', retryBegin);
    const retry = vm.runInNewContext(source.slice(retryBegin, retryEnd) + '\nretryRequest', {
        require, flowError, getAccounts: () => ({ test: {} }), checkStop() {}, flowControl: { run: fn => fn(), wait: fn => fn() }
    });
    const id = trace.create('video', { jobId: 'captured-ip-image-rejected' }); trace.start(id, 'test');
    let failure;
    await trace.run(id, async () => {
        trace.note('video-submit', { rpc: 'eb1hJf', model: 'veo_3_1_i2v_s_lite_6s_low_priority' });
        trace.note('video-submit-accepted', { rpc: 'eb1hJf' });
        await assert.rejects(retry(async () => {
            attempts++;
            try { return await poll(videoIdAt(67), 'test', 'project'); }
            catch (error) { failure = error; throw error; }
        }, 'test'), error => error.code === 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED');
    });
    trace.finish(id, null, failure);
    const job = trace.get(id);
    assert.equal(attempts, 1); assert.equal(polls, 1);
    assert.equal(job.errorCategory, 'input-image-policy');
    assert.equal(job.timeline.filter(event => event.stage === 'video-status-failed').length, 1);
    assert.equal(job.diagnosis.rpc, 'jwpduf');
    assert.equal(job.diagnosis.stage, 'Kiểm tra kết quả tạo video');
    assert.equal(job.diagnosis.failedSubmissions, 0);
    assert.match(job.diagnosis.evidence, /PUBLIC_ERROR_IP_INPUT_IMAGE; IP_PROHIBITED/);
    assert.match(job.diagnosis.nextStep, /Chọn ảnh đầu vào khác/);
});

function apiFailure() {
    const logic = fs.readFileSync(path.join(__dirname, 'logic.js'), 'utf8');
    const handleApiError = vm.runInNewContext(logic.slice(logic.indexOf('function handleApiError('), logic.indexOf('async function sleep(')) + '\nhandleApiError', { flowError, logDebug() {} });
    const server = fs.readFileSync(path.join(__dirname, 'server.js'), 'utf8');
    const begin = server.indexOf('function generationJobError('), end = server.indexOf('// Request khởi tạo', begin);
    const serialize = vm.runInNewContext(server.slice(begin, end) + '\ngenerationJobError', { require, handleApiError });
    return serialize(rejectionAt(67), 'test');
}

test('API preserves the input-image error and marks it non-retryable without expiring the account', () => {
    const result = apiFailure();
    assert.equal(result.success, false);
    assert.equal(result.errorCode, 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED');
    assert.equal(result.googleResponse.publicCode, 'PUBLIC_ERROR_IP_INPUT_IMAGE');
    assert.equal(result.googleResponse.reason, 'IP_PROHIBITED');
    assert.equal(result.retryable, false); assert.equal(result.isAuthError, false);
    assert.match(result.error, /sở hữu trí tuệ/);
});

