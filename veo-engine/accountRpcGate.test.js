const test = require('node:test');
const assert = require('node:assert/strict');
const { AccountRpcGate } = require('./accountRpcGate');

// Fake clock: sleeping advances time.
function gate(options) { let now = 0; const g = new AccountRpcGate({ now: () => now, sleep: async ms => { now += ms; }, ...options }); return { g, at: () => now }; }

test('images and videos of one account have their own spacing (300 ms / 1 s)', async () => {
    const { g, at } = gate();
    const times = [];
    for (let i = 0; i < 4; i++) { await g.beforeSend('acc', 'image'); times.push(at()); }
    assert.deepEqual(times, [0, 300, 600, 900]);
    const { g: v, at: vat } = gate();
    const vt = [];
    for (let i = 0; i < 3; i++) { await v.beforeSend('acc', 'video'); vt.push(vat()); }
    assert.deepEqual(vt, [0, 1000, 2000]);
});

test('a refusal pauses the whole account; FLOW_RPC_INTERVAL_MS-style override applies to both lanes', async () => {
    const { g, at } = gate();
    await g.beforeSend('acc', 'image');
    const delay = g.refused('acc');
    assert.equal(delay, 10000);
    await g.beforeSend('acc', 'video');
    assert.ok(at() >= 10000, 'video waits for the account cooldown too');
    const { g: fixed } = gate({ intervalMs: 2000 });
    assert.deepEqual(fixed.intervals, { image: 2000, video: 2000 });
});
