const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { GenerationQueue } = require('./generationQueue');
const control = require('./flowControl');
const tick = () => new Promise(r => setImmediate(r));
const deferred = () => { let resolve; const promise = new Promise(r => { resolve = r; }); return { promise, resolve }; };
test('Global FIFO per media kind, independent limits across three users', async () => {
    const q = new GenerationQueue(path.join(os.tmpdir(), 'missing-queue-' + Date.now()));
    q.validate({ image: 20, video: 10 });
    const started = { image: [], video: [] }, gates = [], promises = [];
    for (let user = 0; user < 3; user++) for (const kind of ['image', 'video']) {
        for (let i = 0; i < (kind === 'image' ? 30 : 20); i++) {
            const id = `${user}:${i}`, gate = deferred(); gates.push(gate);
            promises.push(q.run(kind, () => { started[kind].push(id); return gate.promise; }, () => {}, { receivedAtMs: promises.length }));
        }
    }
    await tick();
    assert.deepEqual(q.snapshot().active, { image: 20, video: 10, vids: 0 });
    assert.deepEqual(q.snapshot().queued, { image: 70, video: 50, vids: 0 });
    assert.deepEqual(started.image, Array.from({ length: 20 }, (_, i) => `0:${i}`));
    assert.deepEqual(started.video, Array.from({ length: 10 }, (_, i) => `0:${i}`));
    gates.forEach(g => g.resolve()); await Promise.all(promises); await tick();
    assert.deepEqual(q.snapshot().active, { image: 0, video: 0, vids: 0 });
    assert.deepEqual(started.video, [0, 1, 2].flatMap(u => Array.from({ length: 20 }, (_, i) => `${u}:${i}`)));
    clearInterval(q.reloadTimer);
});
test('Persistence, limit changes, failed tasks release capacity, stop rejects queued tasks', async () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'veo-queue-'));
    const file = path.join(dir, 'limits.json'), q = new GenerationQueue(file);
    q.save({ image: 1, video: 1 });
    const loaded = new GenerationQueue(file); assert.deepEqual(loaded.limits, { image: 1, video: 1, vids: 5 });
    assert.throws(() => q.save({ image: 0, video: 1 }));
    assert.deepEqual(JSON.parse(fs.readFileSync(file)), { image: 1, video: 1, vids: 5, perAccount: { image: 50, video: 20, vids: 5 } });
    const gate = deferred(), order = [];
    let priority = 0; q.random = () => ++priority / 100;
    const a = q.run('video', () => { order.push('a'); return gate.promise; });
    const b = q.run('video', () => { order.push('b'); throw new Error('expected'); }).catch(e => e.message);
    const c = q.run('video', () => { order.push('c'); return 42; });
    await tick(); q.save({ image: 1, video: 2 }); await tick();
    assert.equal(await b, 'expected'); assert.equal(await c, 42); assert.deepEqual(order, ['a', 'b', 'c']);
    gate.resolve(); await a; await tick();
    q.save({ image: 1, video: 1 });
    const g = deferred(), running = q.run('image', () => g.promise).catch(e => e.message);
    const pending = q.run('image', () => assert.fail('Stopped task started')).catch(e => e.message);
    await tick(); control.stop(); q.cancel(); assert.equal(await pending, 'STOPPED_BY_USER'); control.reset();
    assert.equal(await running, 'STOPPED_BY_USER');
    g.resolve(); await tick();
    assert.deepEqual(q.snapshot().active, { image: 0, video: 0, vids: 0 });
    clearInterval(q.reloadTimer); clearInterval(loaded.reloadTimer);
    fs.unlinkSync(file); fs.rmdirSync(dir);
});
test('Pause holds queued jobs while running ones finish; resume drains; stop clears pause', async () => {
    const q = new GenerationQueue(path.join(os.tmpdir(), 'missing-queue-pause-' + Date.now()));
    q.validate({ image: 1, video: 1 });
    const started = [], first = deferred();
    const a = q.run('image', () => { started.push('a'); return first.promise; }, () => {}, { receivedAtMs: 1 });
    const b = q.run('image', () => { started.push('b'); return 'b'; }, () => {}, { receivedAtMs: 2 });
    await tick();
    assert.deepEqual(started, ['a']);
    assert.equal(q.pause().paused, true);
    first.resolve('a'); assert.equal(await a, 'a'); await tick(); await tick();
    assert.deepEqual(started, ['a']);
    assert.deepEqual(q.snapshot().queued.image, 1);
    assert.equal(q.resume().paused, false);
    assert.equal(await b, 'b');
    assert.deepEqual(started, ['a', 'b']);
    q.pause(); q.cancel(); assert.equal(q.snapshot().paused, false);
    clearInterval(q.reloadTimer);
});

test('settings saved at the old maximum (20 images / 10 videos) are raised to 50 / 20', t => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'vidora-limits-')); t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
    const limits = require('./studioLimits');
    const old = new GenerationQueue(path.join(dir, 'a.json')); clearInterval(old.reloadTimer);
    old.save({ image: 40, video: 20, vids: 1, perAccount: { image: 20, video: 10, vids: 1 } });
    limits.initialize(old, 2);
    assert.deepEqual([old.perAccount.image, old.perAccount.video, old.limits.image, old.limits.video], [50, 20, 100, 40]);
    const custom = new GenerationQueue(path.join(dir, 'b.json')); clearInterval(custom.reloadTimer);
    custom.save({ image: 5, video: 3, vids: 1, perAccount: { image: 5, video: 3, vids: 1 } });
    limits.initialize(custom, 1);
    assert.deepEqual([custom.perAccount.image, custom.perAccount.video], [5, 3], 'a chosen value is kept');
    assert.throws(() => limits.validate({ image: 51, video: 20 }), /từ 1 đến 50/);
    assert.throws(() => limits.validate({ image: 50, video: 21 }), /từ 1 đến 20/);
});
