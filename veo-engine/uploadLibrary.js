const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const root = path.join(require('./appPaths').WRITE_DIR, 'data', 'upload_library');
const hash = value => crypto.createHash('sha256').update(value).digest('hex');
const bucket = (account, project) => path.join(root, hash(account || 'default').slice(0, 24), hash(project || 'default').slice(0, 24));

function list(account, project) {
    const file = path.join(bucket(account, project), 'index.json');
    try {
        return fs.existsSync(file) ? JSON.parse(fs.readFileSync(file, 'utf8')) : [];
    } catch (_) {
        return [];
    }
}

function find(account, project, digest, type) {
    return list(account, project).find(item => item.digest === digest && item.type === type);
}

function findAnywhere(id, type = null) {
    if (!id || !fs.existsSync(root)) return null;
    try {
        const accDirs = fs.readdirSync(root);
        for (const accDir of accDirs) {
            const fullAccDir = path.join(root, accDir);
            if (!fs.statSync(fullAccDir).isDirectory()) continue;
            const projDirs = fs.readdirSync(fullAccDir);
            for (const projDir of projDirs) {
                const targetDir = path.join(fullAccDir, projDir);
                const indexFile = path.join(targetDir, 'index.json');
                if (fs.existsSync(indexFile)) {
                    try {
                        const items = JSON.parse(fs.readFileSync(indexFile, 'utf8'));
                        const found = items.find(item => item.mediaId === id && (!type || item.type === type));
                        if (found) {
                            const origPath = found.origFile ? path.join(targetDir, found.origFile) : null;
                            const previewPath = found.file ? path.join(targetDir, found.file) : null;
                            const filePath = (origPath && fs.existsSync(origPath)) ? origPath : ((previewPath && fs.existsSync(previewPath)) ? previewPath : null);
                            return { item: found, filePath, dir: targetDir };
                        }
                    } catch (_) {}
                }
            }
        }
    } catch (_) {}
    return null;
}

async function save(account, project, digest, type, mediaId, input, name) {
    const dir = bucket(account, project);
    await fs.promises.mkdir(dir, { recursive: true });
    const buffer = Buffer.isBuffer(input) ? input : Buffer.from(input.includes(',') ? input.split(',')[1] : input, 'base64');
    
    // Lưu tệp gốc đầy đủ chất lượng để tái sử dụng khi sang project mới
    const origFile = hash(mediaId).slice(0, 32) + '_orig' + (type === 'image' ? '.jpg' : '.mp4');
    await fs.promises.writeFile(path.join(dir, origFile), buffer);

    // Lưu preview thumbnail (nếu là ảnh) cho giao diện web
    const file = hash(mediaId).slice(0, 32) + (type === 'image' ? '.jpg' : '.mp4');
    let preview = buffer;
    if (type === 'image') {
        try {
            preview = await require('sharp')(buffer).resize(220, 160, { fit: 'inside', withoutEnlargement: true }).jpeg({ quality: 65 }).toBuffer();
        } catch (_) {
            preview = buffer;
        }
    }
    await fs.promises.writeFile(path.join(dir, file), preview);

    // Không await giữa đọc và ghi index: các upload hoàn tất đồng thời không mất mục.
    const items = list(account, project).filter(item => item.mediaId !== mediaId);
    items.push({
        mediaId,
        account,
        project,
        digest,
        type,
        name: name || (type === 'image' ? 'Ảnh đã upload' : 'Video đã upload'),
        file,
        origFile,
        createdAt: new Date().toISOString()
    });
    fs.writeFileSync(path.join(dir, 'index.json'), JSON.stringify(items));
}

function asset(account, project, id) {
    const item = list(account, project).find(item => item.mediaId === id);
    if (item) return path.join(bucket(account, project), item.file);
    const anywhere = findAnywhere(id);
    return anywhere?.filePath || null;
}

function getOriginalAsset(id, type = null) {
    const anywhere = findAnywhere(id, type);
    if (anywhere && anywhere.filePath && fs.existsSync(anywhere.filePath)) {
        const buffer = fs.readFileSync(anywhere.filePath);
        const mimeType = (type || anywhere.item.type) === 'image' ? 'image/jpeg' : 'video/mp4';
        return {
            buffer,
            base64: `data:${mimeType};base64,` + buffer.toString('base64'),
            filePath: anywhere.filePath,
            item: anywhere.item
        };
    }
    return null;
}

function validate(account, project, id, type) {
    const inCurrent = list(account, project).some(item => item.mediaId === id && item.type === type);
    if (inCurrent) return id;
    const anywhere = findAnywhere(id, type);
    if (anywhere) return id;
    throw new Error('ID tệp không thuộc tài khoản/project hiện tại');
}

module.exports = { list, find, findAnywhere, save, asset, getOriginalAsset, validate, hash };
