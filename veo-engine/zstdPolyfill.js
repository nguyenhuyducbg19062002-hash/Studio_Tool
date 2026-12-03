// zstdPolyfill.js - Cung cấp bộ giải nén zstd (zstdDecompressSync, createZstdDecompress) cho Node.js < 22.15
const zlib = require('node:zlib');
const { Transform } = require('node:stream');

if (typeof zlib.zstdDecompressSync !== 'function') {
    try {
        const fzstd = require('fzstd');
        zlib.zstdDecompressSync = function(buf) {
            return Buffer.from(fzstd.decompress(new Uint8Array(buf)));
        };
        zlib.zstdDecompress = function(buf, callback) {
            try {
                const res = Buffer.from(fzstd.decompress(new Uint8Array(buf)));
                if (typeof callback === 'function') callback(null, res);
                return res;
            } catch (e) {
                if (typeof callback === 'function') callback(e);
                else throw e;
            }
        };
        zlib.createZstdDecompress = function() {
            const chunks = [];
            return new Transform({
                transform(chunk, encoding, callback) {
                    chunks.push(chunk);
                    callback();
                },
                flush(callback) {
                    try {
                        const combined = Buffer.concat(chunks);
                        const result = Buffer.from(fzstd.decompress(new Uint8Array(combined)));
                        this.push(result);
                        callback();
                    } catch (err) {
                        callback(err);
                    }
                }
            });
        };
    } catch (_) {}
}

module.exports = zlib;
