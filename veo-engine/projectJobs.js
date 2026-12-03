// Generation jobs sent from a project carry data.project = { root, kind, id, force }.
//   kind 'reference': a Banana image for one Reference ID, saved to "Ảnh chờ duyệt/<ID>.jpg".
//     Refused when the ID already has an image (approved or pending) unless force = true
//     ("Tạo lại AI"), so "Tạo các ảnh còn thiếu" never makes duplicates.
//   kind 'scene': one video segment, saved to "Videos/<NNN>.mp4" (or _(n) when it exists).
//     Refused when the scene already has a video unless force = true (an explicit re-run), or
//     while the same scene is running. Reference images are re-read when the queue starts the
//     job, so an image approved while the scene waited is the one sent.
// Files are always saved (never overwritten) whatever the global save mode is.
const path = require('path');

function permanent(message, code) { return Object.assign(new Error(message), { code, permanent: true }); }

function prepare(endpoint, data, account) {
    const job = data && data.project;
    if (!job || typeof job !== 'object') return null;
    const scanner = require('./projectScanner');
    const root = scanner.scan(String(job.root || '')).root;
    const id = String(job.id || '').trim().toUpperCase();
    const clean = { ...data };
    delete clean.project;
    if (job.kind === 'reference') {
        if (endpoint !== '/generate-image-pro') throw permanent('Ảnh tham chiếu của dự án phải tạo bằng Banana.', 'PROJECT_JOB_INVALID');
        const refs = require('./projectReferences');
        const listing = refs.list(root);
        const ref = listing.references.find(r => r.id === id);
        if (!ref) throw permanent(`Không có Reference ID ${id} trong dự án.`, 'PROJECT_JOB_INVALID');
        if (!listing.pendingDir) throw permanent('Dự án chưa có thư mục ảnh chờ duyệt.', 'PROJECT_JOB_INVALID');
        if (!job.force && (ref.versions.length || ref.pending.length)) throw permanent(`REFERENCE_EXISTS: ${id} đã có ảnh, không tạo trùng. Dùng “Tạo lại AI” nếu muốn ảnh mới.`, 'REFERENCE_EXISTS');
        clean.segment = id;
        // Outfits (CHAR-X-2…) take the face from the base image CHAR-X-1; a base image may use a
        // face picture chosen by the user. Read now, when the queue starts the job.
        const extra = refs.generationInputs(root, id);
        if (extra.referencePaths.length) {
            clean.referencePaths = extra.referencePaths;
            clean.prompt = `${String(clean.prompt || '').trim()}

${extra.note}`;
        }
        return {
            data: clean, root, kind: 'reference', id,
            async finish(result, account) {
                await require('./mediaSaver').autoSave(result, { account, type: 'image', folder: listing.pendingDir, id: id.toLowerCase(), segment: id });
                if (result && result.success !== false) result.project = { root, kind: 'reference', id, saved: (Array.isArray(result.media) ? result.media : [result.media]).filter(Boolean).map(m => m.savedPath).filter(Boolean) };
                return result;
            }
        };
    }
    if (job.kind === 'scene') {
        if (endpoint !== '/generate-video') throw permanent('Cảnh của dự án phải tạo bằng model video.', 'PROJECT_JOB_INVALID');
        const scenes = require('./projectScenes');
        const state = scenes.list(root);
        const scene = state.scenes.find(s => s.key === id || s.segment === id);
        if (!scene) throw permanent(`Không có cảnh ${id} trong dự án.`, 'PROJECT_JOB_INVALID');
        if (!state.videosDir) throw permanent('Dự án chưa có thư mục video.', 'PROJECT_JOB_INVALID');
        if (scenes.isRunning(root, scene.key)) throw permanent(`SCENE_RUNNING: Cảnh ${scene.key} đang chạy.`, 'SCENE_RUNNING');
        if (!job.force && scene.videos.length) throw permanent(`SCENE_DONE: Cảnh ${scene.key} đã có video (${scene.videos[0].name}), không chạy lại. Bấm “Làm lại” nếu muốn thêm bản mới.`, 'SCENE_DONE');
        if (scene.reviewRefs?.length) throw permanent(`REFERENCE_PENDING_REVIEW: Cảnh ${scene.key} chờ duyệt ảnh mới ${scene.reviewRefs.join(', ')}. Duyệt hoặc Bỏ ảnh đó trước.`, 'REFERENCE_PENDING_REVIEW');
        if (scene.missingRefs.length) throw permanent(`REFERENCE_FILE_MISSING: Cảnh ${scene.key} thiếu ảnh ${scene.missingRefs.join(', ')}.`, 'REFERENCE_FILE_MISSING');
        if (scene.images.length) clean.referencePaths = scene.images.map(i => i.path);
        clean.segment = scene.segment;
        scenes.markRunning(root, scene.key, account || null);
        const errors = require('./projectErrors');
        const request = errors.startRequest(root, scene, clean, account);
        // A failed scene may point at a reference image: re-run the suspect search (no credit).
        const failed = (error, acc) => {
            scenes.markFailed(root, scene.key, acc, error);
            request.finish({ ok: false, account: acc || null, error: errors.errorInfo(error) });
            try { errors.autoFlag(root); } catch (_) {}
        };
        return {
            data: clean, root, kind: 'scene', id: scene.key, hooks: request.hooks,
            progress: (stage, info) => scenes.progress(root, scene.key, stage, info),
            async finish(result, account) {
                if (result && result.success !== false) scenes.progress(root, scene.key, 'save');
                if (!result || result.success === false) { failed(Object.assign(new Error(result?.error || 'Tạo video thất bại'), { code: result?.errorCode }), account); return result; }
                const saveOptions = { account, type: 'video', folder: state.videosDir, id: scene.key, segment: scene.segment };
                await require('./mediaSaver').autoSave(result, saveOptions);
                const media = (Array.isArray(result.media) ? result.media : [result.media]).filter(Boolean);
                // The video is already made (credit spent): one more try a moment later before giving up.
                if (media.length && !media.some(m => m.savedPath)) {
                    await new Promise(resolve => setTimeout(resolve, 3000));
                    await require('./mediaSaver').autoSave(result, saveOptions);
                }
                const saved = media.map(m => m.savedPath).filter(Boolean);
                if (saved.length) {
                    scenes.markDone(root, scene.key, account, saved.map(f => path.basename(f)));
                    request.finish({ ok: true, account: account || null, files: saved.map(f => path.basename(f)) });
                    try { errors.autoFlag(root); } catch (_) {} // a success can clear automatic flags
                } else {
                    // Keep the links: "⤓ Tải lại video" downloads this same video later without making a new one.
                    const downloadUrls = media.map(m => m.downloadUrl || m.url).filter(u => typeof u === 'string' && u);
                    failed(Object.assign(new Error(`SAVE_FAILED: Tạo xong nhưng không lưu được video: ${media.map(m => m.saveError).filter(Boolean).join('; ') || 'không có file'}`), { code: 'SAVE_FAILED', downloadUrls }), account);
                }
                result.project = { root, kind: 'scene', id: scene.key, saved };
                return result;
            },
            fail(error, account) { failed(error, account); }
        };
    }
    // kind 'probe' (E5, costs credit, only on request): a short video with ONE reference image to
    // tell which suspect Google rejects. Results go to .vidora/probes/, never to Videos/.
    if (job.kind === 'probe') {
        if (endpoint !== '/generate-video') throw permanent('Thử ảnh phải dùng model video.', 'PROJECT_JOB_INVALID');
        const probes = require('./projectErrors');
        const ref = require('./projectReferences').list(root).references.find(r => r.id === id);
        if (!ref?.active) throw permanent(`${id} chưa có ảnh để thử.`, 'PROJECT_JOB_INVALID');
        clean.referencePaths = [ref.active.path];
        clean.prompt = probes.probePrompt(id);
        clean.segment = `probe-${id}`;
        const image = ref.active.path;
        return {
            data: clean, root, kind: 'probe', id,
            async finish(result, account) {
                if (!result || result.success === false) { probes.recordProbe(root, id, image, Object.assign(new Error(result?.error || 'Thử ảnh thất bại'), { code: result?.errorCode })); return result; }
                await require('./mediaSaver').autoSave(result, { account, type: 'video', folder: require('path').join(root, require('./projectScanner').META_DIR, 'probes'), id: id.toLowerCase(), segment: `probe-${id}` });
                probes.recordProbe(root, id, image, null);
                result.project = { root, kind: 'probe', id };
                return result;
            },
            fail(error) { probes.recordProbe(root, id, image, error); }
        };
    }
    throw permanent('Loại tác vụ dự án không hợp lệ.', 'PROJECT_JOB_INVALID');
}

module.exports = { prepare, basename: path.basename };
