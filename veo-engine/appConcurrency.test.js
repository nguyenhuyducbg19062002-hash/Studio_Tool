const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');
const os = require('os');
const { AppConcurrency } = require('./appConcurrency');
const Pool = require('./captchaBrowserPool');

test('saved app threads survive restart and open 3 Chrome immediately with no active jobs', async t => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'app-threads-'));
    t.after(() => { for (const f of fs.readdirSync(dir)) fs.unlinkSync(path.join(dir, f)); fs.rmdirSync(dir); });
    const file = path.join(dir, 'app-concurrency.json');
    const settings = new AppConcurrency(file);
    const limits = { image: 500, video: 500, vids: 500 };
    assert.equal(settings.configuredThreads(limits), 500);
    settings.save(61);
    const restarted = new AppConcurrency(file);
    let opened = 0;
    const pool = new Pool({ getBrowserCount: () => restarted.browserCount(), getLoad: () => restarted.configuredThreads(limits), createFetcher: () => ({
        async initBrowser() { opened++; this.isReady = true; this.driver = {}; return true; },
        async close() { this.isReady = false; this.driver = null; }
    }) });
    t.after(() => pool.close());
    assert.equal(await pool.initBrowser(), true);
    assert.equal(opened, 3); assert.equal(pool.snapshot().ready, 3);
    assert.equal(pool._queue.length, 0, 'startup does not depend on incoming requests');
    assert.throws(() => settings.save(0)); assert.throws(() => settings.save('100'));
    assert.equal(restarted.configuredThreads(limits), 61);
    settings.save(60); assert.equal(restarted.configuredThreads(limits), 60);
    assert.equal(fs.readdirSync(dir).filter(f => f.endsWith('.tmp')).length, 0);
});

test('app inline scripts compile after adding thread persistence', () => {
    const html = fs.readFileSync(path.join(__dirname, 'public', 'index.html'), 'utf8');
    const vm = require('vm');
    for (const match of html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)) {
        if (match[1].trim()) new vm.Script(match[1]);
    }
});
