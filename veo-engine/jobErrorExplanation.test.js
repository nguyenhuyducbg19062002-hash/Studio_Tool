const test = require('node:test'), assert = require('node:assert/strict');
const explain = require('./jobErrorExplanation');
test('unknown Flow envelope distinguishes evidence from experimental model hypothesis', () => {
    const d = explain({ error: 'FLOW_RPC_E_4', errorCode: 'FLOW_RPC_E_4', params: { videoModel: 'veo_3_1_t2v_lite_4s' }, timeline: [
        { stage: 'video-submit', experimental: true },
        { stage: 'video-submit-failed', rpc: 'YhhmEf', model: 'veo_3_1_t2v_lite_4s', response: { status: 200 } }
    ] });
    assert.equal(d.httpStatus, 200); assert.equal(d.rpc, 'YhhmEf'); assert.equal(d.failedSubmissions, 1);
    assert.match(d.title, /chưa có nguyên nhân/); assert.match(d.hypothesis, /giả thuyết/);
    assert.match(d.nextStep, /Không đủ căn cứ/);
});
test('successful jobs have no error diagnosis and generic errors remain generic', () => {
    assert.equal(explain({ timeline: [], params: {} }), null);
    const d = explain({ error: 'disk full', params: {}, timeline: [] });
    assert.equal(d.hypothesis, null); assert.equal(d.evidence, 'disk full');
});
