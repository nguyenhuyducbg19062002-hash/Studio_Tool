const fs = require('fs');
const path = require('path');
const axios = require('axios');
const crypto = require('crypto');
const flowControl = require('./flowControl');
const flowError = require('./flowError');
const rpcGate = require('./accountRpcGate');
const uploadLibrary = require('./uploadLibrary');
const { checkVideoFailure } = require('./flowVideoStatus');
const { v4: uuidv4 } = require('uuid');

const {
    getHeaders, logDebug, VIDEO_API_HOST, UPLOAD_API_URL,
    getCaptchaTokenFromService, getAccountType,
    sanitizeMediaId, decodeGoogleOpaqueToken, imageFileToBase64,
    processImageForUpload, resolveVideoUrl, safeGetVideoUrl,
    getAccounts, getFlowSession, createFlowProject, executeFlowRpc, getToken, getCookie,
    getRandomClientHeaders, FLOW_BASE_URL, getAgentForAccount,
    getCreditStatusLogic, METRICS, clearAccountCache,
    ensureProjectForAccount, recordProjectResultSuccess
} = require('./utils');

const SYSTEM_STATE = { is_stopped: false };
const GLOBAL_MEDIA_CACHE = {}; // mediaId -> { projectId, workflowId, is_portrait }
const { resolveImageOptions, buildImageRequest } = require('./bananaModels');

function checkStop() {
    flowControl.assertRunning();
    if (SYSTEM_STATE.is_stopped) throw new Error("STOPPED_BY_USER");
}

function resetStopLogic() {
    flowControl.reset();
    SYSTEM_STATE.is_stopped = false;
}

function stopAllLogic() {
    flowControl.stop();
    SYSTEM_STATE.is_stopped = true;
    IMAGE_UPLOAD_CACHE.clear();
    IMAGE_UPLOAD_PROMISES.clear();
    VIDEO_UPLOAD_CACHE.clear();
    VIDEO_UPLOAD_PROMISES.clear();
}

function handleApiError(e) {
    const errMsg = e.message || String(e);
    const errStr = errMsg.toUpperCase();
    logDebug(`API Error Caught: ${errMsg}`);
    if (e.vidsError) return errMsg;

    if (flowError.status(e) === 429) return "Thao tác quá nhanh, vui lòng thử lại (429)";
    if (flowError.status(e) === 403 || errStr.includes("PERMISSION_DENIED")) return "I am robot (403)";
    if (flowError.kind(e) === "authentication") {
        if (errMsg.length > 30 && (errMsg.includes("Cookie") || errMsg.includes("cookie"))) {
            return errMsg;
        }
        return "Cookie hết hạn hoặc không hợp lệ (401). Vui lòng vào https://flow.google.com trên trình duyệt, copy Cookie tại tab flow.google.com và dán lại vào Tool.";
    }
    if (errStr.includes("STOPPED_BY_USER")) return "STOPPED_BY_USER";
    if (errStr.includes("UNUSUAL_ACTIVITY") || errStr.includes("UNUSUAL")) {
        return "Google Flow tạm khóa do gửi yêu cầu quá dồn dập (Unusual Activity). Hệ thống đang tự nghỉ giãn cách hoặc bạn vui lòng đợi 1-2 phút.";
    }
    if (errStr.includes("CAPTCHA")) return "Lỗi xác thực (Captcha). Vui lòng khởi động lại app";
    return `Lỗi: ${errMsg}`;
}

async function sleep(ms) {
    return flowControl.sleep(ms);
}

async function pollVideoResult(operation, headers) {
    const opName = operation.name || (operation.operation && operation.operation.name);
    for (let i = 0; i < 300; i++) {
        checkStop();
        await sleep(2000);
        try {
            logDebug(`Polling operation: ${opName}`);
            const res = await axios.get(`https://${VIDEO_API_HOST}/v1/flowOperations/${opName}`, { headers, timeout: 30000 });
            if (res.status === 200 && res.data) {
                const data = res.data;
                if (data.done) {
                    if (data.error) {
                        logDebug(`Operation Error: ${JSON.stringify(data.error)}`);
                        throw new Error(`API Error: ${data.error.message || 'Operation failed'}`);
                    }
                    return data.response || {};
                }
            }
        } catch (e) {
            if (e.message === "STOPPED_BY_USER") throw e;
            checkStop();
        }
    }
    throw new Error("Timeout Polling (Video quá lâu).");
}

async function pollMediaResult(mediaInfo, headers) {
    for (let i = 0; i < 300; i++) {
        checkStop();
        await sleep(2000);
        try {
            logDebug(`Polling media: ${mediaInfo.name} (Project: ${mediaInfo.projectId})`);
            const payload = { media: [mediaInfo] };
            const res = await axios.post(`https://${VIDEO_API_HOST}/v1/video:batchCheckAsyncVideoGenerationStatus`, payload, { headers, timeout: 30000 });
            if (res.status === 200 && res.data) {
                const mediaList = res.data.media || [];
                if (mediaList.length > 0) {
                    const item = mediaList[0];
                    const status = item.mediaMetadata?.mediaStatus?.mediaGenerationStatus;
                    logDebug(`Media Status: ${status}`);

                    if (status === 'MEDIA_GENERATION_STATUS_SUCCESSFUL') {
                        return item;
                    }
                    if (status === 'MEDIA_GENERATION_STATUS_FAILED' || status === 'MEDIA_GENERATION_STATUS_REJECTED') {
                        const errNode = item.mediaMetadata?.mediaStatus?.error || item.error || {};
                        const errMsg = errNode.message || 'No error message';
                        const error = new Error(`API Media Failed: ${status} - ${errMsg}`);
                        error.code = errNode.code || status;
                        error.googleResponse = { stage: 'media-status', status: res.status, data: res.data };
                        throw error;
                    }
                }
            }
        } catch (e) {
            if (e.message === "STOPPED_BY_USER") throw e;
            if (e.message && e.message.includes("API Media Failed")) throw e;
            logDebug(`Error in pollMediaResult: ${e.message}`);
        }
    }
    throw new Error("Timeout Polling Media (Video quá lâu).");
}

async function pollMultipleVideoResults(operations, headers) {
    return Promise.all(operations.map(op => pollVideoResult(op, headers)));
}

async function uploadImageLogic(base64Img, token) {
    const processedB64 = await processImageForUpload(base64Img);
    const payload = {
        imageInput: {
            rawImageBytes: processedB64,
            mimeType: "image/jpeg",
            isUserUploaded: true
        },
        clientContext: { tool: "ASSET_MANAGER" }
    };
    const res = await axios.post(UPLOAD_API_URL, payload, { headers: getHeaders(token), timeout: 60000 });
    if (res.status !== 200) throw new Error(`Upload Failed: ${res.status}`);
    const mediaId = res.data?.mediaGenerationId?.mediaGenerationId;
    if (!mediaId) throw new Error("No mediaGenerationId returned.");
    return mediaId;
}

const IMAGE_UPLOAD_CACHE = new Map();
const IMAGE_UPLOAD_PROMISES = new Map();
async function uploadImageBananaProLogic(base64Img, tokenOrAcc, targetProjectId = null) {
    if (typeof base64Img !== 'string' || !base64Img.trim()) throw new Error('Thiếu ảnh cần upload');
    if (!getAccounts()[tokenOrAcc]) throw new Error('Upload ảnh cần profile cụ thể');
    const processedB64 = await processImageForUpload(base64Img);
    const session = await getFlowSession(tokenOrAcc);
    const projectId = targetProjectId || (typeof ensureProjectForAccount === 'function' ? await ensureProjectForAccount(tokenOrAcc, session) : (session?.project_id || await createFlowProject(tokenOrAcc, session)));
    if (!projectId) throw new Error('Không tạo được project để upload ảnh');
    const digest = uploadLibrary.hash(processedB64 + ':' + (getAccounts()[tokenOrAcc].uploadRevision || '0'));
    const key = `${tokenOrAcc}:${projectId}:${digest}`;
    const saved = uploadLibrary.find(tokenOrAcc, projectId, digest, 'image');
    if (saved) return saved.mediaId;
    if (IMAGE_UPLOAD_CACHE.has(key)) return IMAGE_UPLOAD_CACHE.get(key);
    if (IMAGE_UPLOAD_PROMISES.has(key)) return IMAGE_UPLOAD_PROMISES.get(key);
    const promise = uploadImageBananaProUncached(processedB64, tokenOrAcc, projectId).then(async id => {
        await uploadLibrary.save(tokenOrAcc, projectId, digest, 'image', id, processedB64);
        checkStop();
        IMAGE_UPLOAD_CACHE.set(key, id);
        return id;
    }).finally(() => IMAGE_UPLOAD_PROMISES.delete(key));
    IMAGE_UPLOAD_PROMISES.set(key, promise);
    return promise;
}
async function uploadImageBananaProUncached(base64Img, tokenOrAcc, targetProjectId = null) {
    if (typeof base64Img !== 'string' || !base64Img.trim()) throw new Error('Thiếu ảnh cần upload');
    const cleanB64 = base64Img;

    const accs = getAccounts();
    const accName = tokenOrAcc && accs[tokenOrAcc] ? tokenOrAcc : null;
    if (!accName) throw new Error('Upload ảnh cần chọn một profile cụ thể');
    const session = await getFlowSession(accName);
    const projectId = targetProjectId || (typeof ensureProjectForAccount === 'function' ? await ensureProjectForAccount(accName, session) : (session?.project_id || await createFlowProject(accName, session)));
    if (!projectId) throw new Error('Không lấy được Project ID để upload ảnh');

    const uploadName = `upload_${Date.now()}.jpg`;
    const uuid1 = uuidv4().toUpperCase();
    const uuid2 = uuidv4().toUpperCase();
    const buildInnerReq = (recaptchaToken) => JSON.stringify([
        [null, 22, null, null, null, projectId, null, null, null, null, [recaptchaToken, 1]],
        cleanB64,
        "image/jpeg",
        1,
        null, null, null, null,
        uploadName,
        null,
        uuid1,
        uuid2
    ]);

    logDebug(`Flow Uploading image via RPC maseQ (project ${projectId})...`);
    const res = await executeFlowRpc(accName, "maseQ", buildInnerReq, projectId);

    let mediaId = null;
    if (Array.isArray(res) && res.length > 0 && Array.isArray(res[0])) {
        mediaId = res[0][0];
    }
    if (!mediaId) {
        const m = String(JSON.stringify(res)).match(/([a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12})/);
        if (m) mediaId = m[1];
    }

    if (!mediaId) {
        throw new Error(`Không nhận được Image ID từ Google Flow: ${String(res).substring(0, 200)}`);
    }

    const cleanId = sanitizeMediaId(mediaId);
    logDebug(`Google Flow Uploaded Image ID: ${cleanId}`);
    return cleanId;
}

async function uploadImageForVideoLogic(base64Img, tokenOrAcc, isPortrait = false, targetProjectId = null) {
    const cleanId = await uploadImageBananaProLogic(base64Img, tokenOrAcc, targetProjectId);
    GLOBAL_MEDIA_CACHE[cleanId] = {
        projectId: targetProjectId || "",
        workflowId: "",
        is_portrait: isPortrait
    };
    return cleanId;
}

const VIDEO_UPLOAD_CACHE = new Map();
const VIDEO_UPLOAD_PROMISES = new Map();

function readVideoInput(videoInput) {
    return require('./videoInput').readVideoInput(videoInput);
}

async function videoUploadLogic(videoInput, filename, tokenOrAcc, targetProjectId = null) {
    const accs = getAccounts();
    const accName = tokenOrAcc && accs[tokenOrAcc] ? tokenOrAcc : null;
    if (!accName) throw new Error('Upload video cần một profile cụ thể');

    const buffer = readVideoInput(videoInput);
    const mimeType = require('./videoInput').videoMime(buffer);
    if (!buffer.length) throw new Error('File video rỗng');
    const safeName = String(filename || `upload_${Date.now()}.mp4`).replace(/[\r\n]/g, '_');
    const digest = crypto.createHash('sha1').update(buffer).update(getAccounts()[accName].uploadRevision || '0').digest('hex');
    const uploadSession = await getFlowSession(accName);
    const uploadProjectId = targetProjectId || (typeof ensureProjectForAccount === 'function' ? await ensureProjectForAccount(accName, uploadSession) : (uploadSession.project_id || await createFlowProject(accName, uploadSession)));
    if (!uploadProjectId) throw new Error('Không tạo được project để upload video');
    const cacheKey = `${accName}:${uploadProjectId}:${digest}`;
    const savedVideo = uploadLibrary.find(accName, uploadProjectId, digest, 'video');
    if (savedVideo) return { mediaId: savedVideo.mediaId, projectId: uploadProjectId };
    if (VIDEO_UPLOAD_CACHE.has(cacheKey)) return VIDEO_UPLOAD_CACHE.get(cacheKey);
    if (VIDEO_UPLOAD_PROMISES.has(cacheKey)) return VIDEO_UPLOAD_PROMISES.get(cacheKey);

    const promise = (async () => {
        const session = uploadSession;
        const projectId = uploadProjectId;
        if (!projectId) throw new Error('Không lấy được Project ID để upload video');

        const uploadUrl = `${FLOW_BASE_URL}/upload/v1/flow/upload/video/${projectId}`;
        const commonHeaders = {
            ...getRandomClientHeaders(accName),
            'Cookie': session.cookie,
            'Origin': FLOW_BASE_URL,
            'Referer': `${FLOW_BASE_URL}/project/${projectId}`,
            'Slug': encodeURIComponent(safeName)
        };
        const axiosOptions = {
            timeout: 180000,
            maxBodyLength: Infinity,
            maxContentLength: Infinity,
            httpsAgent: getAgentForAccount(accName),
            validateStatus: status => status >= 200 && status < 300
        };

        logDebug(`📤 [${accName}] Bắt đầu upload video ${safeName} (${buffer.length} bytes)...`);
        const startRes = await axios.post(uploadUrl, '', {
            ...axiosOptions,
            headers: {
                ...commonHeaders,
                'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8',
                'X-Goog-Upload-Protocol': 'resumable',
                'X-Goog-Upload-Command': 'start',
                'X-Goog-Upload-Header-Content-Length': String(buffer.length),
                'X-Goog-Upload-Header-Content-Type': mimeType
            }
        });
        const controlUrl = startRes.headers['x-goog-upload-url'] || startRes.headers['x-goog-upload-control-url'];
        if (!controlUrl) throw new Error('Google Flow không trả URL upload video');

        const finalRes = await axios.post(controlUrl, buffer, {
            ...axiosOptions,
            headers: {
                ...commonHeaders,
                'Content-Type': mimeType,
                'Content-Length': String(buffer.length),
                'X-Goog-Upload-Command': 'upload, finalize',
                'X-Goog-Upload-Offset': '0'
            }
        });
        const mediaId = finalRes.data && (finalRes.data.mediaId || finalRes.data.media?.name);
        if (!mediaId) throw new Error(`Google Flow không trả Video ID: ${JSON.stringify(finalRes.data).slice(0, 300)}`);
        const result = { mediaId: sanitizeMediaId(mediaId), projectId, workflowId: finalRes.data.workflow?.name || '' };
        await uploadLibrary.save(accName, projectId, digest, 'video', result.mediaId, buffer, safeName);
        checkStop();
        VIDEO_UPLOAD_CACHE.set(cacheKey, result);
        logDebug(`✅ [${accName}] Upload video thành công: ${result.mediaId}`);
        return result;
    })().finally(() => VIDEO_UPLOAD_PROMISES.delete(cacheKey));

    VIDEO_UPLOAD_PROMISES.set(cacheKey, promise);
    return promise;
}

async function _generateProImageCore(prompt, ar, tokenOrAcc, count = 1, referenceImageIds = [], imageModel = 'banana-2.1', thinkingLevel) {
    checkStop();
    const start = Date.now();
    const selectedModel = resolveImageOptions(imageModel, thinkingLevel);

    const accs = getAccounts();
    const accName = tokenOrAcc && accs[tokenOrAcc] ? tokenOrAcc : null;
    const session = await getFlowSession(accName);
    const projectId = await ensureProjectForAccount(accName, session);

    // Google Flow Banana Image (BELUGA) Aspect Ratio Protobuf Enum:
    // 1 = SQUARE (1:1), 2 = PORTRAIT (9:16), 3 = LANDSCAPE (16:9)
    let arNum = 3;
    let safeAspectRatio = "IMAGE_ASPECT_RATIO_LANDSCAPE";
    if (ar) {
        const upperAr = String(ar).toUpperCase();
        if (upperAr.includes("PORTRAIT") || upperAr.includes("9:16")) {
            arNum = 2;
            safeAspectRatio = "IMAGE_ASPECT_RATIO_PORTRAIT";
        } else if (upperAr.includes("SQUARE") || upperAr.includes("1:1")) {
            arNum = 1;
            safeAspectRatio = "IMAGE_ASPECT_RATIO_SQUARE";
        } else if (upperAr.includes("LANDSCAPE") || upperAr.includes("16:9")) {
            arNum = 3;
            safeAspectRatio = "IMAGE_ASPECT_RATIO_LANDSCAPE";
        }
    }

    // Đảm bảo các ảnh tham chiếu tồn tại trong project hiện tại; nếu thuộc project cũ thì tự động upload lại
    const validRefIds = [];
    for (const refId of (referenceImageIds || [])) {
        const cleanId = sanitizeMediaId(refId);
        if (!cleanId) continue;
        const inCurrent = uploadLibrary.list(accName, projectId).some(item => item.mediaId === cleanId && item.type === 'image');
        if (inCurrent) {
            validRefIds.push(cleanId);
        } else {
            const assetData = uploadLibrary.getOriginalAsset(cleanId, 'image');
            if (assetData && assetData.base64) {
                logDebug(`🔄 [I2I:Reupload] Ảnh tham chiếu "${cleanId}" thuộc project cũ. Tự động upload lại vào project hiện tại "${projectId}"...`);
                const newId = await uploadImageBananaProLogic(assetData.base64, accName, projectId);
                logDebug(`✅ [I2I:Reupload] Đã upload ảnh sang project mới thành công: ${cleanId} -> ${newId}`);
                validRefIds.push(newId);
            } else {
                validRefIds.push(cleanId);
            }
        }
    }

    const results = [];
    const numImages = Math.max(1, count);

    for (let i = 0; i < numImages; i++) {
        checkStop();
        const seed = (Math.floor(Date.now()) % 1000000000) + i;
        const uuid1 = uuidv4().toUpperCase();
        const uuid2 = uuidv4().toUpperCase();
        const batchUuid = uuidv4().toUpperCase();

        const buildInnerReq = (recaptchaToken) => JSON.stringify(buildImageRequest({ prompt, aspectRatio: arNum, projectId,
            captchaToken: recaptchaToken, seed, requestId: uuid1, workflowId: uuid2, batchId: batchUuid,
            referenceImageIds: validRefIds, imageModel: selectedModel.imageModel, thinkingLevel: selectedModel.thinkingLevel }));

        logDebug(`Generating image ${i + 1}/${numImages} with ${selectedModel.imageModel} (${selectedModel.imageModelKey}, ar=${arNum}) via RPC ogiZ0b...`);
        const res = await executeFlowRpc(accName, "ogiZ0b", buildInnerReq, projectId);
        const resStr = String(typeof res === 'object' ? JSON.stringify(res) : res);

        const urlMatch = resStr.match(/https:\/\/flow-content\.google\/image\/[a-f0-9-]+(?:\?[^"'\s\\\]]+)?/);
        const imageIdMatch = resStr.match(/([a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12})/);

        if (urlMatch) {
            const imgUrl = urlMatch[0].replace(/\\u003d/g, '=').replace(/\\u0026/g, '&');
            const imgId = imageIdMatch ? imageIdMatch[1] : uuidv4();
            results.push({
                id: uuidv4(),
                type: "image-pro",
                ...selectedModel,
                resolution: '1080p',
                prompt,
                url: imgUrl,
                downloadUrl: imgUrl,
                createdAt: new Date().toISOString(),
                duration: parseFloat(((Date.now() - start) / 1000).toFixed(2)),
                aspectRatio: safeAspectRatio.split('_').pop().toLowerCase(),
                fullAspectRatio: safeAspectRatio,
                mediaGenerationId: imgId
            });
        } else {
            logDebug(`Failed to find image url in ogiZ0b response: ${resStr.substring(0, 300)}`);
        }
    }

    if (results.length === 0) {
        throw new Error("Google Flow không trả về hình ảnh (phản hồi trống hoặc yêu cầu bị từ chối). Cookie vẫn có thể đang hợp lệ.");
    }

    if (typeof recordProjectResultSuccess === 'function') {
        recordProjectResultSuccess(accName, results.length);
    }

    return { success: true, media: results };
}

// Wrapper truy vết: mỗi lần gọi đều có ID, profile, số luồng đang chạy, thời gian và lý do lỗi
async function generateProImageLogic(prompt, ar, tokenOrAcc, count = 1, referenceImageIds = [], imageModel = 'banana-2.1', thinkingLevel) {
    const id = ++METRICS.taskSeq;
    const acc = (typeof tokenOrAcc === 'string' && tokenOrAcc.length < 60) ? tokenOrAcc : 'token';
    const shortPrompt = String(prompt || '').replace(/\s+/g, ' ').substring(0, 45);
    const t0 = Date.now();
    METRICS.inflight++;
    METRICS.inflightByAcc[acc] = (METRICS.inflightByAcc[acc] || 0) + 1;
    logDebug(`▶️ [IMG#${id}][${acc}] Bắt đầu | đang chạy=${METRICS.inflight} (${acc}:${METRICS.inflightByAcc[acc]}) | "${shortPrompt}"`);
    try {
        const result = await _generateProImageCore(prompt, ar, tokenOrAcc, count, referenceImageIds, imageModel, thinkingLevel);
        METRICS.ok++;
        recordProjectResultSuccess(acc, (result?.media?.length) || count);
        logDebug(`✅ [IMG#${id}][${acc}] Xong sau ${Date.now() - t0}ms (${result.media.length} ảnh)`);
        return result;
    } catch (e) {
        const cancelled = flowError.kind(e) === 'cancelled';
        if (cancelled) METRICS.cancelled = (METRICS.cancelled || 0) + 1; else METRICS.fail++;
        const msg = String((e && e.message) || e).replace(/\s+/g, ' ').substring(0, 220);
        logDebug(`${cancelled ? '⏹' : '❌'} [IMG#${id}][${acc}] ${cancelled ? 'Đã dừng' : 'Lỗi'} sau ${Date.now() - t0}ms: ${msg}`);
        throw e;
    } finally {
        METRICS.inflight--;
        METRICS.inflightByAcc[acc] = Math.max(0, (METRICS.inflightByAcc[acc] || 1) - 1);
    }
}

async function upscaleProImageLogic(mediaId, resolution, token, prompt = "", ar = "", accountName) {
    checkStop();
    resolution = require('./public/mediaQuality').normalize('image', resolution, true);
    const acc = accountName || token;
    require('./creditPolicy').assertAllowed(acc, '/upscale-pro-image', {});
    const start = Date.now();
    const session = await getFlowSession(acc);
    const source = await executeFlowRpc(acc, 'as29s', JSON.stringify([mediaId]), session.project_id);
    if (source?.[0] !== mediaId || !source?.[1]) throw new Error('Không lấy được metadata ảnh nguồn để upscale');
    const projectId = source[1];
    const res = await executeFlowRpc(acc, 'SPrCad', captchaToken => JSON.stringify(
        require('./flowMediaRequests').imageUpscale({ mediaId, resolution, projectId, captchaToken })
    ), projectId);
    // SPrCad returns [media metadata, encoded JPEG]. Never use the source thumbnail.
    const encoded = res?.[1];
    if (typeof encoded !== 'string' || !encoded) throw new Error('Upscale ảnh không trả về dữ liệu ảnh');
    const finalUrl = /^(https?:|data:)/.test(encoded) ? encoded : 'data:image/jpeg;base64,' + encoded;
    return { success: true, media: {
        id: uuidv4(), type: 'image-pro', prompt: prompt || 'Upscaled ' + resolution,
        url: finalUrl, downloadUrl: finalUrl, createdAt: new Date().toISOString(),
        duration: Number(((Date.now() - start) / 1000).toFixed(2)), isUpscaled: true,
        resolution, fullAspectRatio: ar, sourceMediaId: mediaId,
        mediaGenerationId: res?.[0]?.[0] || mediaId
    } };
}

async function upscaleVideoLogic(mediaId, resolution, token, accountName, ar, prompt = "") {
    checkStop();
    resolution = require('./public/mediaQuality').normalize('video', resolution, true);
    const acc = accountName || token;
    require('./creditPolicy').assertAllowed(acc, '/upscale-video', {});
    const start = Date.now();
    const session = await getFlowSession(acc);
    const currentProjectId = session.project_id;
    const source = await executeFlowRpc(acc, 'as29s', JSON.stringify([mediaId]), currentProjectId);
    if (source?.[0] !== mediaId || !source?.[1] || !source?.[2]) throw new Error('Không lấy được metadata video nguồn để upscale');
    const projectId = source[1], assetId = source[2];
    const requestId = uuidv4().toUpperCase(), batchId = uuidv4().toUpperCase();
    const sourceAspectRatio = source?.[7]?.[0]?.[16] === 1 ? '9:16' : '16:9';
    const aspectRatio = ar || sourceAspectRatio;
    const res = await executeFlowRpc(acc, 'p0UkFb', captchaToken => JSON.stringify(
        require('./flowMediaRequests').videoUpscale({ mediaId, assetId, aspectRatio, projectId, captchaToken, requestId, batchId })
    ), projectId);
    const newMediaId = require('./flowMediaRequests').videoId(res);
    if (typeof newMediaId !== 'string' || !newMediaId.endsWith('_upsampled')) throw new Error('Upscale video không trả về mediaId đã nâng cấp');
    const videoUrl = await pollFlowVideo(newMediaId, acc, projectId);
    return { success: true, media: {
        id: uuidv4(), type: 'video', prompt: prompt || 'Upscaled ' + resolution,
        url: videoUrl, downloadUrl: videoUrl, createdAt: new Date().toISOString(),
        duration: Number(((Date.now() - start) / 1000).toFixed(2)), isUpscaled: true,
        resolution, fullAspectRatio: aspectRatio, sourceMediaId: mediaId, mediaGenerationId: newMediaId
    } };
}

async function pollFlowVideo(videoId, accName, projectId = null, maxWait = 360) {
    const startTime = Date.now();
    logDebug(`⏳ Bắt đầu chờ video ${videoId} hoàn tất...`);

    // Chờ 2 giây trước khi bắt đầu đợt poll đầu tiên để bắt nhanh nhất có thể
    await sleep(2000);

    let pollCount = 0;
    while ((Date.now() - startTime) / 1000 < maxWait) {
        checkStop();
        pollCount++;
        require('./jobProgress').report('render-poll', { polls: pollCount, seconds: Math.round((Date.now() - startTime) / 1000), maxWait });

        // 1. Gọi as29s để lấy link video hoàn thành
        try {
            const urlReq = JSON.stringify([videoId]);
            const urlRes = await executeFlowRpc(accName, "as29s", urlReq, projectId);
            const urlStr = String(typeof urlRes === 'object' ? JSON.stringify(urlRes) : urlRes);

            const m = urlStr.match(/https:\/\/flow-content\.google\/video\/[^"'\s\\\]]+/);
            if (m) {
                const videoUrl = m[0].replace(/\\u003d/g, '=').replace(/\\u0026/g, '&');
                logDebug(`🎉 Video hoàn thành! URL: ${videoUrl}`);
                return videoUrl;
            }
        } catch (e) {
            logDebug(`as29s fetch error: ${e.message}`);
        }

        // 2. Gọi jwpduf mỗi 2 vòng (~4s) để kiểm tra phát hiện video lỗi/policy sớm nhất, giải phóng luồng ngay
        if (pollCount % 2 === 0) {
            try {
                const statusReq = JSON.stringify([null, null, [[videoId]]]);
                const statusResponse = await executeFlowRpc(accName, "jwpduf", statusReq, projectId);
                checkVideoFailure(statusResponse, videoId);
                logDebug(`Polling jwpduf #${pollCount} (${Math.round((Date.now() - startTime) / 1000)}s)...`);
            } catch (e) {
                if (e.permanent) {
                    const trace = require('./jobDiagnostics');
                    trace.note('video-status-failed', { rpc: 'jwpduf', videoId, code: e.code || null,
                        response: trace.safeObject(require('./googleErrorDetails').details(e)),
                        error: trace.safeObject(e.message), retryable: false });
                    throw e;
                }
                logDebug(`Polling jwpduf error: ${e.message}`);
            }
        }

        // Nghỉ đúng 2s cho mỗi lần poll tiếp theo
        await sleep(2000);
    }

    throw new Error(`Quá thời gian chờ (${maxWait}s) nhưng video chưa hoàn tất.`);
}

async function _generateVideoCore(prompt, ar, token, accName, startImageBase64 = null, startImagePath = null, endImageBase64 = null, endImagePath = null, count = 1, isExtend = false, previousMediaId = null, imagePaths = null, relaxed = false, videoModel = 'veo_3_lite', videoDuration = 8, sourceVideoBase64 = null, sourceVideoPath = null, sourceVideoName = null, sourceVideoMediaId = null, isStartEnd = false) {
    const isStartEndMode = Boolean(isStartEnd || endImageBase64 || endImagePath);
    checkStop();
    require('./creditPolicy').assertAllowed(accName || token, '/generate-video', { videoModel, relaxed });
    if (isExtend || previousMediaId) {
        const extRes = await generateExtendLogic(prompt, ar, token, accName, previousMediaId, relaxed, videoModel, videoDuration);
        return {
            success: true,
            media: [extRes.media]
        };
    }
    const start = Date.now();
    const durationPlan = require('./public/videoDurations').plan(videoModel, videoDuration, !!(sourceVideoMediaId || sourceVideoBase64 || sourceVideoPath), { relaxed, hasImages: !!(startImageBase64 || startImagePath || imagePaths?.length), hasEndImage: !!(endImageBase64 || endImagePath), isStartEnd: isStartEndMode });

    if (durationPlan.experimental && (startImageBase64 || startImagePath || endImageBase64 || endImagePath || imagePaths?.length || relaxed)) {
        throw Object.assign(new Error('Experimental Veo 4s supports text-to-video only, without relaxed mode'), { permanent: true, httpStatus: 400 });
    }
    const acc = accName || token;
    const session = typeof getFlowSession === 'function' ? await getFlowSession(acc) : null;
    const projectId = typeof ensureProjectForAccount === 'function' ? await ensureProjectForAccount(acc, session) : (session?.project_id || 'default');

    const isPortrait = String(ar).toUpperCase().includes("PORTRAIT") || String(ar).includes("9:16");
    const arNum = isPortrait ? 1 : 2;
    const safeAr = isPortrait ? "VIDEO_ASPECT_RATIO_PORTRAIT" : "VIDEO_ASPECT_RATIO_LANDSCAPE";

    // Handle Image Upload for Image-to-Video
    const resolveReferenceImage = async input => {
        let mediaId = null;
        if (input && typeof input === 'object') {
            if (input.mediaId) mediaId = sanitizeMediaId(input.mediaId);
            else input = input.base64 || (input.path ? imageFileToBase64(input.path) : null);
        } else if (typeof input === 'string') {
            const trimmed = input.trim();
            const isLikelyMediaId = (/^[a-f0-9-]{32,}$/i.test(trimmed) || /^[a-zA-Z0-9_-]{20,}$/.test(trimmed)) &&
                !trimmed.startsWith('data:') && !trimmed.includes('/') && !trimmed.includes('\\') && !fs.existsSync(trimmed);
            if (isLikelyMediaId) mediaId = sanitizeMediaId(trimmed);
        }

        if (mediaId) {
            // 1. Nếu mediaId đã tồn tại trong project hiện tại -> dùng luôn
            const inCurrent = uploadLibrary.list(acc, projectId).some(item => item.mediaId === mediaId && item.type === 'image');
            if (inCurrent) return mediaId;

            // 2. Nếu mediaId thuộc project khác hoặc project vừa được tạo mới -> tự động upload lại vào project hiện tại!
            const assetData = uploadLibrary.getOriginalAsset(mediaId, 'image');
            if (assetData && assetData.base64) {
                logDebug(`🔄 [I2V:Reupload] Ảnh tham chiếu "${mediaId}" thuộc project cũ. Tự động upload lại vào project hiện tại "${projectId}"...`);
                const newMediaId = await uploadImageForVideoLogic(assetData.base64, acc, isPortrait, projectId);
                logDebug(`✅ [I2V:Reupload] Đã upload ảnh sang project mới thành công: ${mediaId} -> ${newMediaId}`);
                return newMediaId;
            }

            return uploadLibrary.validate(acc, projectId, mediaId, 'image');
        }

        if (typeof input !== 'string' || !input.trim()) {
            const error = new Error('INVALID_IMAGE_INPUT: Ảnh tham chiếu cần base64, path hoặc mediaId');
            error.permanent = true; error.code = 'INVALID_IMAGE_INPUT'; throw error;
        }
        const base64 = !input.startsWith('data:') && input.length < 32768 && fs.existsSync(input) ? imageFileToBase64(input) : input;
        return uploadImageForVideoLogic(base64, acc, isPortrait, projectId);
    };
    let startImageId = null;
    if (startImageBase64) startImageId = await resolveReferenceImage(startImageBase64);
    else if (startImagePath) startImageId = await resolveReferenceImage({ path: startImagePath });

    const referenceImageIds = startImageId ? [startImageId] : [];
    for (const input of imagePaths || []) {
        const id = await resolveReferenceImage(input);
        if (!referenceImageIds.includes(id)) referenceImageIds.push(id);
    }
    if (!startImageId && referenceImageIds.length) startImageId = referenceImageIds[0];
    const isI2v = Boolean(startImageId);
    let endImageId = null;
    if (endImageBase64) endImageId = await resolveReferenceImage(endImageBase64);
    else if (endImagePath) endImageId = await resolveReferenceImage({ path: endImagePath });
    const modelStr = String(videoModel).toLowerCase();
    const isOmi = require('./public/videoDurations').isOmi(modelStr);
    if (!isOmi && !isStartEndMode && referenceImageIds.length > 3) throw new Error('Veo Ingredients tối đa 3 ảnh mỗi request; không gửi toàn bộ ảnh batch vào cùng một video');
    if (!isOmi && (sourceVideoMediaId || sourceVideoBase64 || sourceVideoPath)) throw new Error('Chỉ model Omni hỗ trợ video nguồn');
    let uploadedVideoId = sourceVideoMediaId ? sanitizeMediaId(sourceVideoMediaId) : null;
    if (uploadedVideoId) {
        const inCurrent = uploadLibrary.list(acc, projectId).some(item => item.mediaId === uploadedVideoId && item.type === 'video');
        if (!inCurrent) {
            const assetData = uploadLibrary.getOriginalAsset(uploadedVideoId, 'video');
            if (assetData && assetData.filePath && fs.existsSync(assetData.filePath)) {
                logDebug(`🔄 [V2V:Reupload] Video nguồn "${uploadedVideoId}" thuộc project cũ. Tự động upload lại vào project hiện tại "${projectId}"...`);
                const uploadResult = await videoUploadLogic(assetData.filePath, assetData.item?.name || 'video_reupload.mp4', acc, projectId);
                uploadedVideoId = uploadResult.mediaId;
                logDebug(`✅ [V2V:Reupload] Đã upload video sang project mới thành công: -> ${uploadedVideoId}`);
            } else {
                uploadLibrary.validate(acc, projectId, uploadedVideoId, 'video');
            }
        }
    }
    if (!uploadedVideoId && (sourceVideoBase64 || sourceVideoPath)) {
        const uploadResult = await videoUploadLogic(sourceVideoPath || sourceVideoBase64, sourceVideoName, acc, projectId);
        uploadedVideoId = uploadResult.mediaId;
    }
    const isV2v = Boolean(uploadedVideoId);
    if (isV2v && !isOmi) throw new Error('Upload Video chỉ hỗ trợ model Omi');
    const isLowPriority = !isOmi && (modelStr.includes("low_priority") || modelStr.includes("0credit") || modelStr.includes("relax") || Boolean(relaxed));
    if (isLowPriority && getAccountType(acc) !== 'ultra') throw new Error('Model video 0 credit chỉ dành cho tài khoản Ultra');
    const lowPrioritySuffix = durationPlan.seconds === 8 ? 'low_priority' : `${durationPlan.seconds}s_low_priority`;

    let modelKey = "";
    if (durationPlan.experimental) {
        modelKey = 'veo_3_1_t2v_lite_4s';
    } else if (isStartEndMode) {
        if (!startImageId) throw new Error('Start–End cần ít nhất ảnh đầu (start)');
        modelKey = isOmi ? require('./flowMediaRequests').omiFrameModel(durationPlan.seconds, !!endImageId) : endImageId
            ? require('./flowMediaRequests').startEndModel(durationPlan.seconds, isLowPriority)
            : require('./flowMediaRequests').startOnlyModel(durationPlan.seconds, isLowPriority);
    } else if (isV2v) {
        modelKey = "macaron_cookie_edit";
    } else if (isOmi) {
        const durTag = `${durationPlan.seconds}s`;
        modelKey = isI2v ? `macaron_cookie_r2v_${durTag}` : `macaron_cookie_t2v_${durTag}`;
    } else if (isLowPriority) {
        modelKey = isI2v ? 'veo_3_1_r2v_lite_low_priority' : `veo_3_1_t2v_lite_${lowPrioritySuffix}`;
    } else {
        modelKey = isI2v ? "veo_3_1_r2v_lite" : "veo_3_1_t2v_lite";
    }

    logDebug(`🎬 Bắt đầu tạo video (${isV2v ? 'V2V' : (isI2v ? 'I2V' : 'T2V')}) - Model: ${modelKey}, AR: ${arNum}, Acc: ${acc}`);

    let startCrop, endCrop;
    if (isStartEndMode) {
        const cropFor = async id => {
            const media = await executeFlowRpc(acc, 'as29s', JSON.stringify([id]), projectId);
            const dimensions = media?.[0] === id ? media?.[6]?.[2] : null;
            return require('./flowMediaRequests').centerCrop(dimensions?.[0], dimensions?.[1], safeAr);
        };
        if (endImageId) {
            [startCrop, endCrop] = await Promise.all([cropFor(startImageId), cropFor(endImageId)]);
        } else if (startImageId) {
            startCrop = await cropFor(startImageId);
        }
    }

    const finalMedia = [];
    const numVideos = Math.max(1, count);

    for (let i = 0; i < numVideos; i++) {
        checkStop();
        require('./creditPolicy').assertAllowed(acc, '/generate-video', { videoModel, relaxed });
        const uuid1 = uuidv4().toUpperCase();
        const uuid2 = uuidv4().toUpperCase();
        const batchUuid = uuidv4().toUpperCase();

        let rpcid = "";
        let buildInnerReq = null;

        if (isStartEndMode) {
            if (endImageId) {
                rpcid = 'nprQif';
                buildInnerReq = captchaToken => JSON.stringify(require('./flowMediaRequests').startEnd({
                    prompt, modelKey, aspectRatio: arNum, startId: startImageId, endId: endImageId,
                    startCrop, endCrop, requestId: uuid1, workflowId: uuid2, projectId, captchaToken, batchId: batchUuid
                }));
            } else {
                rpcid = 'eb1hJf';
                buildInnerReq = captchaToken => JSON.stringify(require('./flowMediaRequests').startOnly({
                    prompt, modelKey, aspectRatio: arNum, startId: startImageId,
                    startCrop, requestId: uuid1, workflowId: uuid2, projectId, captchaToken, batchId: batchUuid
                }));
            }
        } else if (isV2v) {
            rpcid = "jIps6";
            const videoInputSpec = [null, null, [[[prompt]]]];
            const reqItem = [
                [null, uploadedVideoId, 0, 240], // Video nguồn: chỉ 8 giây, đúng payload web (30 fps).
                videoInputSpec,
                "macaron_cookie_edit",
                arNum,
                [null, null, null, null, uuid1, uuid2],
                null, null, null,
                referenceImageIds.length ? referenceImageIds.map(id => [null, id]) : null
            ];
            buildInnerReq = (recaptchaToken) => JSON.stringify([
                [reqItem],
                [null, 22, null, null, null, projectId, null, null, null, null, [recaptchaToken, 1]],
                [batchUuid, 2]
            ]);
        } else if (isI2v) {
            rpcid = "MZZa6b";
            const videoInputSpec = [null, null, [[[prompt]]]];
            const reqItem = [
                videoInputSpec,
                referenceImageIds.map(id => [null, id]),
                modelKey,
                arNum,
                null,
                [null, null, null, null, uuid1, uuid2]
            ];
            buildInnerReq = (recaptchaToken) => JSON.stringify([
                [reqItem],
                [null, 22, null, null, null, projectId, null, null, null, null, [recaptchaToken, 1]],
                [batchUuid, 2]
            ]);
        } else {
            rpcid = "YhhmEf";
            const videoInputSpec = [null, null, [[[prompt]]]];
            const reqItem = [
                videoInputSpec,
                modelKey,
                arNum,
                null,
                [null, null, null, null, uuid1, uuid2]
            ];
            buildInnerReq = (recaptchaToken) => JSON.stringify([
                [reqItem],
                [null, 22, null, null, null, projectId, null, null, null, null, [recaptchaToken, 1]],
                [batchUuid, 2]
            ]);
        }

        logDebug(`Dispatching video creation RPC ${rpcid}...`);
        require('./creditPolicy').assertAllowed(acc, '/generate-video', { videoModel, relaxed });
        const trace = require('./jobDiagnostics');
        trace.note('video-submit', { rpc: rpcid, model: modelKey, requestedSeconds: durationPlan.seconds, experimental: !!durationPlan.experimental });
        let res;
        try {
            res = await executeFlowRpc(acc, rpcid, buildInnerReq, projectId);
            trace.note('video-submit-accepted', { rpc: rpcid, model: modelKey });
        } catch (error) {
            trace.note('video-submit-failed', { rpc: rpcid, model: modelKey, code: error.code || null,
                response: trace.safeObject(require('./googleErrorDetails').details(error)),
                error: trace.safeObject(error.message), retryable: !!error.retryable });
            throw error;
        }
        const resStr = String(typeof res === 'object' ? JSON.stringify(res) : res);

        let videoId = null;
        if (Array.isArray(res)) {
            if (res.length > 3 && Array.isArray(res[3]) && res[3].length > 0 && Array.isArray(res[3][0])) {
                videoId = res[3][0][0];
            } else if (res.length > 2 && Array.isArray(res[2]) && res[2].length > 0 && Array.isArray(res[2][0])) {
                videoId = res[2][0][0];
            }
        }

        if (!videoId) {
            const uuids = resStr.match(/[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}/g) || [];
            for (const u of uuids) {
                if (u !== projectId && !referenceImageIds.includes(u) && u !== endImageId && u !== uploadedVideoId && u.toUpperCase() !== batchUuid) {
                    videoId = u;
                    break;
                }
            }
        }

        if (!videoId) {
            throw new Error(`Không lấy được Video ID từ Google Flow: ${resStr.substring(0, 200)}`);
        }

        logDebug(`✅ Video ID: ${videoId}. Đang chờ Google render...`);
        const videoUrl = await pollFlowVideo(videoId, acc, projectId);
        if (typeof recordProjectResultSuccess === 'function') recordProjectResultSuccess(acc, 1);


        finalMedia.push({
            id: uuidv4(),
            type: "video",
            prompt,
            url: videoUrl,
            downloadUrl: videoUrl,
            resolution: '720p',
            videoModel: isOmi ? 'omi-1.2' : videoModel,
            videoModelKey: modelKey,
            requestedDurationSeconds: durationPlan.seconds,
            ...(durationPlan.experimental ? { durationMode: 'experimental-native', experimentalModel: true } : {
                videoDurationSeconds: durationPlan.seconds, nativeDurationSeconds: durationPlan.nativeSeconds, durationMode: 'native'
            }),
            duration: parseFloat(((Date.now() - start) / 1000).toFixed(2)),
            fullAspectRatio: safeAr,
            mediaGenerationId: videoId
        });
    }

    return { success: true, media: finalMedia };
}

// Wrapper truy vết tạo video: có ID, profile, số luồng đang chạy, thời gian và lý do lỗi
async function generateVideoLogic(prompt, ar, token, accName, startImageBase64 = null, startImagePath = null, endImageBase64 = null, endImagePath = null, count = 1, isExtend = false, previousMediaId = null, imagePaths = null, relaxed = false, videoModel = 'veo_3_lite', videoDuration = 8, sourceVideoBase64 = null, sourceVideoPath = null, sourceVideoName = null, sourceVideoMediaId = null, isStartEnd = false) {
    const id = ++METRICS.taskSeq;
    const acc = accName || (typeof token === 'string' && token.length < 60 ? token : 'default');
    const shortPrompt = String(prompt || '').replace(/\s+/g, ' ').substring(0, 45);
    const t0 = Date.now();
    METRICS.inflight++;
    METRICS.inflightByAcc[acc] = (METRICS.inflightByAcc[acc] || 0) + 1;
    logDebug(`▶️ [VID#${id}][${acc}] Bắt đầu | đang chạy=${METRICS.inflight} (${acc}:${METRICS.inflightByAcc[acc]}) | model=${videoModel} | "${shortPrompt}"`);
    try {
        const result = await _generateVideoCore(prompt, ar, token, accName, startImageBase64, startImagePath, endImageBase64, endImagePath, count, isExtend, previousMediaId, imagePaths, relaxed, videoModel, videoDuration, sourceVideoBase64, sourceVideoPath, sourceVideoName, sourceVideoMediaId, isStartEnd);
        METRICS.ok++;
        logDebug(`✅ [VID#${id}][${acc}] Xong sau ${Date.now() - t0}ms (${result.media.length} video)`);
        return result;
    } catch (e) {
        const cancelled = flowError.kind(e) === 'cancelled';
        if (cancelled) METRICS.cancelled = (METRICS.cancelled || 0) + 1; else METRICS.fail++;
        const msg = String((e && e.message) || e).replace(/\s+/g, ' ').substring(0, 220);
        logDebug(`${cancelled ? '⏹' : '❌'} [VID#${id}][${acc}] ${cancelled ? 'Đã dừng' : 'Lỗi'} sau ${Date.now() - t0}ms: ${msg}`);
        throw e;
    } finally {
        METRICS.inflight--;
        METRICS.inflightByAcc[acc] = Math.max(0, (METRICS.inflightByAcc[acc] || 1) - 1);
    }
}

async function generateExtendLogic(prompt, ar, token, accName, prevId, relaxed = false, videoModel = 'veo_3_lite', videoDuration = 10) {
    checkStop();
    require('./creditPolicy').assertAllowed(accName || token, '/generate-extend', { videoModel, relaxed });
    const id = ++METRICS.taskSeq;
    const acc = accName || (typeof token === 'string' && token.length < 60 ? token : 'default');
    const shortPrompt = String(prompt || '').replace(/\s+/g, ' ').substring(0, 45);
    const t0 = Date.now();

    METRICS.inflight++;
    METRICS.inflightByAcc[acc] = (METRICS.inflightByAcc[acc] || 0) + 1;

    logDebug("\n" + "=".repeat(50));
    logDebug(`▶️ [EXT#${id}][${acc}] Bắt đầu nối cảnh (Extend Video) | prevId: ${prevId} | model=${videoModel} | "${shortPrompt}"`);

    try {
        if (!prevId) {
            throw new Error("Extend Video thất bại: Không tìm thấy ID video gốc (previousMediaId).");
        }

        const sanitizedId = sanitizeMediaId(prevId);
        const session = await getFlowSession(acc);
        let projectId = session.project_id || (await createFlowProject(acc, session)) || "";

        const isPortrait = String(ar).toUpperCase().includes("PORTRAIT") || String(ar).includes("9:16");
        const arNum = isPortrait ? 1 : 2;
        const safeAr = isPortrait ? "VIDEO_ASPECT_RATIO_PORTRAIT" : "VIDEO_ASPECT_RATIO_LANDSCAPE";

        // 1. Lấy thông tin video gốc từ as29s
        let assetId = sanitizedId;
        let durationSec = videoDuration ? Number(videoDuration) : 8;

        try {
            const as29sRes = await executeFlowRpc(acc, "as29s", JSON.stringify([sanitizedId]), projectId);
            if (Array.isArray(as29sRes)) {
                if (as29sRes[1]) projectId = as29sRes[1];
                if (as29sRes[2]) assetId = as29sRes[2];
            }
        } catch (e) {
            logDebug(`⚠️ [EXT#${id}] as29s cho prevId không thành công (dùng id gốc): ${e.message}`);
        }

        // 2. Tạo hoặc lấy Scene từ video/asset qua rqZuUc
        let sceneId = null;
        try {
            const sceneReq = JSON.stringify(["projects/" + projectId, [assetId], null, null, 1]);
            const sceneRes = await executeFlowRpc(acc, "rqZuUc", sceneReq, projectId);
            if (Array.isArray(sceneRes)) {
                if (sceneRes[0] && sceneRes[0][0]) {
                    sceneId = sceneRes[0][0];
                }
                const durVal = sceneRes[1]?.[0]?.[2]?.[1]?.[0];
                if (durVal) durationSec = Number(durVal);
            }
        } catch (e) {
            logDebug(`⚠️ [EXT#${id}] rqZuUc với assetId thất bại: ${e.message}`);
            try {
                const sceneReq2 = JSON.stringify(["projects/" + projectId, [sanitizedId], null, null, 1]);
                const sceneRes2 = await executeFlowRpc(acc, "rqZuUc", sceneReq2, projectId);
                if (Array.isArray(sceneRes2) && sceneRes2[0] && sceneRes2[0][0]) {
                    sceneId = sceneRes2[0][0];
                    const durVal = sceneRes2[1]?.[0]?.[2]?.[1]?.[0];
                    if (durVal) durationSec = Number(durVal);
                }
            } catch (e2) {
                logDebug(`⚠️ [EXT#${id}] rqZuUc với sanitizedId cũng thất bại: ${e2.message}`);
            }
        }

        if (!sceneId) {
            sceneId = uuidv4();
        }

        logDebug(`🎬 [EXT#${id}] Scene ID: ${sceneId}, Asset ID: ${assetId}, Project ID: ${projectId}, Duration: ${durationSec}s`);

        // 3. Tính toán frame nối cảnh (overlap window: 24 fps, 1 giây cuối)
        const fps = 24;
        const endFrame = Math.max(24, Math.round(durationSec * fps));
        const startFrame = Math.max(1, endFrame - fps + 1);

        // 4. Xác định model nối cảnh
        const accType = getAccountType(acc);
        const isPaid = (accType === "ultra" || accType === "pro");
        const extModelStr = String(videoModel).toLowerCase();
        const isLowPriority = extModelStr.includes("low_priority") || extModelStr.includes("0credit") || extModelStr.includes("relax") || Boolean(relaxed);
        if (isLowPriority && accType !== 'ultra') throw new Error('Model video 0 credit chỉ dành cho tài khoản Ultra');

        let modelKey = (isPaid && !isLowPriority) ? "veo_3_1_extension_lite" : "veo_3_1_extension_lite_low_priority";

        logDebug(`🚀 [EXT#${id}][${acc}] Gửi RPC fZytfe (Model: ${modelKey}, AR: ${arNum}, Frames: ${startFrame}-${endFrame})...`);

        const uuid1 = uuidv4().toUpperCase();
        const uuid2 = uuidv4().toUpperCase();
        const batchUuid = uuidv4().toUpperCase();

        const reqItem = [
            [
                null,
                sanitizedId,
                startFrame,
                endFrame
            ],
            [
                null,
                null,
                [
                    [
                        [
                            prompt
                        ]
                    ]
                ]
            ],
            modelKey,
            arNum,
            null,
            [
                sceneId,
                null,
                null,
                null,
                uuid1,
                uuid2
            ]
        ];

        const buildInnerReq = (recaptchaToken) => JSON.stringify([
            [reqItem],
            [null, 22, null, null, null, projectId, null, null, null, null, [recaptchaToken, 1]],
            [batchUuid, 2, null, [sceneId, 1]]
        ]);

        require('./creditPolicy').assertAllowed(acc, '/generate-extend', { videoModel, relaxed });
        const res = await executeFlowRpc(acc, "fZytfe", buildInnerReq, projectId);
        const resStr = String(typeof res === 'object' ? JSON.stringify(res) : res);

        let videoId = null;
        if (Array.isArray(res)) {
            if (res.length > 3 && Array.isArray(res[3]) && res[3].length > 0 && Array.isArray(res[3][0])) {
                videoId = res[3][0][0];
            } else if (res.length > 2 && Array.isArray(res[2]) && res[2].length > 0 && res[2][0]?.[3]?.[4]) {
                videoId = res[2][0][3][4];
            }
        }

        if (!videoId) {
            const uuids = resStr.match(/[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}/g) || [];
            for (const u of uuids) {
                if (u !== projectId && u !== sanitizedId && u !== assetId && u !== sceneId && u.toUpperCase() !== batchUuid) {
                    videoId = u;
                    break;
                }
            }
        }

        if (!videoId) {
            throw new Error(`Không lấy được Extended Video ID từ Google Flow: ${resStr.substring(0, 200)}`);
        }

        logDebug(`✅ [EXT#${id}][${acc}] Extended Video ID: ${videoId}. Đang chờ Google render...`);
        const videoUrl = await pollFlowVideo(videoId, acc, projectId);

        GLOBAL_MEDIA_CACHE[videoId] = { projectId, sceneId, is_portrait: isPortrait };
        METRICS.ok++;
        logDebug(`🎉 [EXT#${id}][${acc}] Nối cảnh thành công sau ${Date.now() - t0}ms -> ${videoUrl}`);

        return {
            success: true,
            media: {
                id: uuidv4(),
                type: "video",
                prompt,
                url: videoUrl,
                downloadUrl: videoUrl,
                duration: parseFloat(((Date.now() - t0) / 1000).toFixed(2)),
                fullAspectRatio: safeAr,
                mediaGenerationId: videoId
            }
        };
    } catch (e) {
        const cancelled = flowError.kind(e) === 'cancelled';
        if (cancelled) METRICS.cancelled = (METRICS.cancelled || 0) + 1; else METRICS.fail++;
        const msg = String((e && e.message) || e).replace(/\s+/g, ' ').substring(0, 220);
        logDebug(`${cancelled ? '⏹' : '❌'} [EXT#${id}][${acc}] ${cancelled ? 'Đã dừng' : 'Lỗi'} sau ${Date.now() - t0}ms: ${msg}`);
        throw e;
    } finally {
        METRICS.inflight--;
        METRICS.inflightByAcc[acc] = Math.max(0, (METRICS.inflightByAcc[acc] || 1) - 1);
    }
}

async function retryRequest(func, ...args) {
    return flowControl.run(() => retryRequestInternal(func, ...args));
}
async function retryRequestInternal(func, ...args) {
    const accounts = getAccounts();
    const targetAcc = args.find(arg => typeof arg === 'string' && accounts[arg]) || null;
    let didSync401 = false;
    const MAX_ATTEMPTS = 4;
    for (let attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
        checkStop();
        try {
            return await flowControl.wait(() => require('./captchaGeneration').runAttempt(() => func(...args)));
        } catch (error) {
            checkStop();
            if (flowError.kind(error) === 'cancelled' || error.permanent) throw error;
            require('./jobDiagnostics').note('attempt-error', { attempt, code: error.code || null,
                response: require('./jobDiagnostics').safeObject(require('./googleErrorDetails').details(error)),
                error: require('./adminDebug').redact(error.message || String(error)).slice(0, 2000),
                category: require('./jobDiagnostics').category(error.message || '') });
            const kind = flowError.kind(error);
            if (kind === 'daily-quota') throw error;
            if (kind === 'authentication' || kind === 'forbidden') {
                if (!targetAcc || didSync401 || attempt === MAX_ATTEMPTS) throw error;
                didSync401 = true;
                clearAccountCache(targetAcc);
                logDebug(`🔒 [RETRY ${kind === 'forbidden' ? '403' : '401'}] Làm mới cookie cho [${targetAcc}] một lần.`);
                const refreshed = await flowControl.wait(() => require('./utils').autoRefreshProfileCookie(targetAcc));
                if (!refreshed?.success) throw error;
                continue;
            }
            if (!['busy', 'rpc', 'forbidden', 'captcha', 'quota', 'internal'].includes(kind)) throw error;
            if (targetAcc && !error.cooldownRecorded && ['busy', 'rpc', 'forbidden', 'quota'].includes(kind)) {
                error.cooldownMs = rpcGate.refused(targetAcc, error.captchaGeneration);
                error.cooldownRecorded = true;
            }
            // One retry owner. The next attempt rebuilds the payload and obtains a fresh token.
            // A server refusal does not justify resetting healthy Chrome workers or creating projects.
            if (attempt === MAX_ATTEMPTS) { error.retryable = true; throw error; }
            logDebug(`⏳ [RETRY][${targetAcc || 'profile'}] ${kind}: thử lại với token mới (${attempt}/${MAX_ATTEMPTS - 1}).`);
            if (targetAcc && error.cooldownRecorded) {
                await rpcGate.waitForCooldown(targetAcc);
                await sleep(Math.floor(Math.random() * 3000) + 500);
            } else {
                await sleep(Math.min(1000 * attempt, 5000));
            }
        }
    }
}

module.exports = {
    SYSTEM_STATE,
    checkStop, resetStopLogic, stopAllLogic, handleApiError, retryRequest,
    pollVideoResult, pollMediaResult, pollMultipleVideoResults, pollFlowVideo,
    uploadImageLogic, uploadImageBananaProLogic, uploadImageForVideoLogic, videoUploadLogic,
    generateProImageLogic, upscaleProImageLogic, upscaleVideoLogic,
    generateVideoLogic, generateExtendLogic
};
