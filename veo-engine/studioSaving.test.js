const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs'), path = require('path'), os = require('os');
const saver = require('./mediaSaver');
const data = 'data:image/png;base64,aGVsbG8=';
test('saves to chosen folder, separates images/videos, avoids overwriting and cleans failed downloads', async t => {
    const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'banana-save-test-'));
    t.after(() => { const target = path.resolve(directory); assert.ok(target.startsWith(path.resolve(os.tmpdir()) + path.sep) && path.basename(target).startsWith('banana-save-test-')); fs.rmSync(target, { recursive: true, force: true }); });
    const options = { url: data, account: 'pro_one', stt: 'same', directory };
    const results = await Promise.all([saver.save(options), saver.save(options)]);
    assert.notEqual(results[0].path, results[1].path);
    for (const r of results) { assert.equal(path.dirname(r.path), path.join(directory, 'Images')); assert.equal(fs.readFileSync(r.path, 'utf8'), 'hello'); }
    const video = await saver.save({ ...options, type: 'video' }); assert.equal(path.dirname(video.path), path.join(directory, 'Videos'));
    const before = fs.readdirSync(path.join(directory, 'Images'));
    await assert.rejects(saver.save({ ...options, url: 'http://invalid.test/error' }), /HTTPS/);
    assert.deepEqual(fs.readdirSync(path.join(directory, 'Images')).sort(), before.sort());
    const axios = require('axios'), get = axios.get;
    axios.get = async () => ({ headers: { 'content-type': 'image/png' }, data: require('stream').Readable.from((async function* () { yield Buffer.from('partial'); throw new Error('download interrupted'); })()) });
    try { await assert.rejects(saver.save({ ...options, url: 'https://flow-content.google/image/test' }), /download interrupted/); assert.deepEqual(fs.readdirSync(path.join(directory, 'Images')).sort(), before.sort()); }
    finally { axios.get = get; }
});
test('automatic saves preserve successful generation on download failure and skip already saved files', async () => {
    const save = saver.save; let calls = 0;
    saver.save = async options => { calls++; if (options.url.includes('failure')) throw new Error('DISK_FULL fixture'); return { path: 'C:\\fixture\\image.jpg', filename: 'image.jpg' }; };
    try {
        const result = { success: true, media: [{ url: 'https://test/success' }, { url: 'https://test/failure' }, { url: 'https://test/old', savedPath: 'C:\\old.jpg' }] };
        await saver.autoSave(result, { account: 'pro_one', type: 'image', id: 'job' });
        assert.equal(result.success, true); assert.equal(result.media[0].savedPath, 'C:\\fixture\\image.jpg'); assert.match(result.media[1].saveError, /DISK_FULL/); assert.equal(calls, 2);
        await saver.autoSave(result, { account: 'pro_one', type: 'image', id: 'job' }); assert.equal(calls, 3);
    } finally { saver.save = save; }
});
test('files are named by the sheet STT segment so editors can match them to the script', async t => {
    const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'banana-save-test-'));
    t.after(() => { const target = path.resolve(directory); assert.ok(path.basename(target).startsWith('banana-save-test-')); fs.rmSync(target, { recursive: true, force: true }); });
    const one = await saver.save({ url: data, account: 'pro_one', type: 'video', segment: '7', directory });
    assert.equal(path.basename(one.path), '007.mp4');
    const again = await saver.save({ url: data, account: 'pro_two', type: 'video', segment: 7, directory });
    assert.equal(path.basename(again.path), '007_(1).mp4', 'a redo of the same segment never overwrites the first file');
    const second = await saver.save({ url: data, account: 'pro_one', type: 'video', segment: '12', index: 1, total: 2, directory });
    assert.equal(path.basename(second.path), '012_2.mp4');
    const plain = await saver.save({ url: data, account: 'pro_one', type: 'video', stt: 'abc_1', directory });
    assert.equal(path.basename(plain.path), 'pro_one_abc_1.mp4', 'typed prompts without a segment keep the old name');
    const calls = []; const save = saver.save; saver.save = async o => { calls.push(o); return { path: 'x', filename: 'x' }; };
    try { await saver.autoSave({ success: true, media: [{ url: 'a' }, { url: 'b' }] }, { account: 'pro_one', type: 'video', id: 'job', segment: '273' }); }
    finally { saver.save = save; }
    assert.deepEqual(calls.map(c => [c.segment, c.index, c.total]), [['273', 0, 2], ['273', 1, 2]]);
});
test('a file locked for a moment by Windows (EPERM on rename) is retried instead of losing the video', async t => {
    const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'banana-save-test-'));
    t.after(() => { const target = path.resolve(directory); assert.ok(path.basename(target).startsWith('banana-save-test-')); fs.rmSync(target, { recursive: true, force: true }); });
    const rename = fs.promises.rename; let calls = 0;
    fs.promises.rename = async (...args) => { if (++calls <= 3) throw Object.assign(new Error('EPERM: operation not permitted, rename'), { code: 'EPERM' }); return rename(...args); };
    try {
        const saved = await saver.save({ url: data, account: 'pro_one', type: 'video', segment: '7', directory });
        assert.equal(path.basename(saved.path), '007.mp4'); assert.equal(fs.readFileSync(saved.path, 'utf8'), 'hello'); assert.equal(calls, 4);
    } finally { fs.promises.rename = rename; }
    // Still locked after every retry: the bytes are copied over the reserved file, nothing is thrown away.
    fs.promises.rename = async () => { throw Object.assign(new Error('EPERM'), { code: 'EPERM' }); };
    try {
        const saved = await saver.save({ url: data, account: 'pro_one', type: 'video', segment: '8', directory });
        assert.equal(fs.readFileSync(saved.path, 'utf8'), 'hello');
        assert.deepEqual(fs.readdirSync(path.join(directory, 'Videos')).filter(f => f.endsWith('.part')), []);
    } finally { fs.promises.rename = rename; }
});
