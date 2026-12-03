// patch-camoufox.js - Tu dong va loi zstdDecompressSync cho Camoufox tren Node.js < 22.15
const fs = require('fs');
const path = require('path');

const targetFile = path.join(__dirname, 'node_modules', 'camoufox', 'dist', 'fpgen', 'model.js');
if (fs.existsSync(targetFile)) {
    try {
        let content = fs.readFileSync(targetFile, 'utf8');
        let modified = false;

        if (!content.includes('fzstdDecompress')) {
            content = content.replace(
                'import * as zlib from "node:zlib";',
                'import * as zlib from "node:zlib";\nimport { decompress as fzstdDecompress } from "fzstd";'
            );
            modified = true;
        }

        if (content.includes('zlib.zstdDecompressSync(fs.readFileSync(path.join(dir, VALUES_DAT_ZST)))')) {
            content = content.replace(
                'const data = zlib.zstdDecompressSync(fs.readFileSync(path.join(dir, VALUES_DAT_ZST)));',
                'const raw = fs.readFileSync(path.join(dir, VALUES_DAT_ZST));\n    const data = typeof zlib.zstdDecompressSync === "function" ? zlib.zstdDecompressSync(raw) : Buffer.from(fzstdDecompress(new Uint8Array(raw)));'
            );
            modified = true;
        }

        if (content.includes('return parseOrdered(zlib.zstdDecompressSync(fs.readFileSync(file)).toString("utf-8"));')) {
            content = content.replace(
                'return parseOrdered(zlib.zstdDecompressSync(fs.readFileSync(file)).toString("utf-8"));',
                'const raw = fs.readFileSync(file);\n    const data = typeof zlib.zstdDecompressSync === "function" ? zlib.zstdDecompressSync(raw) : Buffer.from(fzstdDecompress(new Uint8Array(raw)));\n    return parseOrdered(data.toString("utf-8"));'
            );
            modified = true;
        }

        if (modified) {
            fs.writeFileSync(targetFile, content, 'utf8');
            console.log('✅ [Patch] Đã vá tương thích zstd cho Camoufox thành công.');
        }
    } catch (err) {
        console.warn('⚠️ [Patch] Không thể vá model.js:', err.message);
    }
}
