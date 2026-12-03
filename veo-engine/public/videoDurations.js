(function (root) {
    const isOmi = model => /^(omi(?:-1\.2)?|omni(?:-1\.2)?|abra)$/i.test(String(model));
    const omiSeconds = Object.freeze([4, 6, 8, 10, 15]);
    const isZeroCredit = (model, relaxed = false) => /low_priority|0credit|relax/i.test(String(model)) || relaxed === true;
    function plan(model = 'veo_3_lite', value = 8, hasSourceVideo = false, options = {}) {
        if (model === 'veo_3_1_t2v_lite_4s') {
            if (hasSourceVideo) throw Object.assign(new Error('Experimental Veo 4s supports text-to-video only'), { code: 'INVALID_VIDEO_DURATION', permanent: true, httpStatus: 400 });
            return { seconds: 4, nativeSeconds: null, omi: false, experimental: true };
        }
        const seconds = Number(value ?? 8), omi = isOmi(model);
        const allowed = omi ? omiSeconds : [4, 6, 8];
        if (!Number.isInteger(seconds) || !allowed.includes(seconds) || hasSourceVideo && seconds !== 8) {
            const e = new Error(hasSourceVideo ? 'Video nguồn Omi hiện chỉ hỗ trợ đầu ra 8s' : `Thời lượng ${omi ? 'Omi' : 'Veo'} phải là ${allowed.join(', ')} giây`);
            e.code = 'INVALID_VIDEO_DURATION'; e.permanent = true; e.httpStatus = 400; throw e;
        }
        if (omi && options.hasEndImage && seconds === 15) {
            throw Object.assign(new Error('Log hiện tại chưa có model Omi 1.2 Start-End hai ảnh 15s; cần payload xác minh từ Flow. Start-only và Image to Video hỗ trợ 15s.'), { code: 'NATIVE_DURATION_UNAVAILABLE', permanent: true, httpStatus: 400 });
        }
        if (!omi && seconds !== 8 && !isZeroCredit(model, options.relaxed)) {
            const e = new Error('Chưa xác minh payload Flow cho Veo 4/6s gốc. Không tạo clip 8s thay thế và không cắt video.');
            e.code = 'NATIVE_DURATION_UNAVAILABLE'; e.permanent = true; e.httpStatus = 400; throw e;
        }
        if (!omi && seconds !== 8 && options.hasImages && !options.hasEndImage && !options.isStartEnd) {
            throw Object.assign(new Error('Image to Video (thành phần) của Veo 0 credit chỉ hỗ trợ 8s; 4/6s dành cho Text to Video và Start-End'), { code: 'NATIVE_DURATION_UNAVAILABLE', permanent: true, httpStatus: 400 });
        }
        return { seconds, nativeSeconds: seconds, omi };
    }
    // Native lengths the model accepts for this mode (same rules as plan()).
    function allowed(model, options = {}) {
        if (isOmi(model)) return [...omiSeconds];
        return isZeroCredit(model, options.relaxed) && options.textVideo ? [4, 6, 8] : [8];
    }
    // Script length → nearest native length at or above it (9s → 10s, 13s → 15s); longer than the
    // model's maximum → maximum. Missing / invalid length → 8s, which every model supports.
    function fit(model, value, options = {}) {
        const list = allowed(model, options), wanted = Number(value);
        if (value === null || value === undefined || value === '' || !Number.isFinite(wanted) || wanted <= 0) return { seconds: list.includes(8) ? 8 : list.at(-1), requested: null, capped: false };
        const seconds = list.find(n => n >= wanted - 1e-9) ?? list.at(-1);
        return { seconds, requested: wanted, capped: wanted > seconds };
    }
    // Component (ingredient) images per video task (Flow, 11/2026): Omni 1.2 up to 10, the older
    // Omni up to 7, Veo Fast / Lite up to 3.
    const maxImages = model => isOmi(model) ? (/1\.2/.test(String(model)) ? 10 : 7) : 3;
    const api = { isOmi, isZeroCredit, omiSeconds, plan, maxImages, allowed, fit };
    if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.videoDurations = api;
})(typeof window === 'undefined' ? this : window);
