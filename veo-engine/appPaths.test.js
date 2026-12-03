const test = require('node:test');
const assert = require('node:assert');
const path = require('path');
const { resolveWriteDir, unixBrowsers } = require('./appPaths');

test('data stays next to the code on Windows and when run from source', () => {
    assert.strictEqual(resolveWriteDir({ env: {}, platform: 'win32', codeDir: 'D:\Apps\VidoraStudio\resources\app', home: 'C:\Users\a' }), path.resolve('D:\Apps\VidoraStudio\resources\app'));
    assert.strictEqual(resolveWriteDir({ env: {}, platform: 'darwin', codeDir: '/Users/a/VidoraStudio', home: '/Users/a' }), path.resolve('/Users/a/VidoraStudio'));
});

test('a macOS .app keeps its data in Application Support, VIDORA_HOME wins', () => {
    const codeDir = '/Applications/Vidora Studio.app/Contents/Resources/app';
    assert.strictEqual(resolveWriteDir({ env: {}, platform: 'darwin', codeDir, home: '/Users/a' }), path.join('/Users/a', 'Library', 'Application Support', 'Vidora Studio'));
    assert.strictEqual(resolveWriteDir({ env: { VIDORA_HOME: '/tmp/v' }, platform: 'darwin', codeDir, home: '/Users/a' }), path.resolve('/tmp/v'));
});

test('Chrome is looked up in the macOS Applications folders', () => {
    const list = unixBrowsers('/Users/a');
    assert.ok(list.includes('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'));
    assert.ok(list.includes(path.join('/Users/a', 'Applications', 'Google Chrome.app', 'Contents', 'MacOS', 'Google Chrome')));
});
