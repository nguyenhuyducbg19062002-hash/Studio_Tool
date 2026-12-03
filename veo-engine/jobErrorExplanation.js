module.exports = function explain(job) {
    const events = job.timeline || [];
    const failures = events.filter(e => e.stage === 'video-submit-failed');
    const latest = failures.at(-1);
    const response = latest?.response || job.response || {};
    const code = job.errorCode || latest?.code;
    if (!job.error && !latest) return null;
    if (require('./flowError').kind({ code, message: job.error, googleResponse: job.response }) === 'input-image-policy') {
        const statusFailure = events.findLast(e => e.stage === 'video-status-failed');
        const statusResponse = job.response || statusFailure?.response || {};
        const submission = events.findLast(e => e.stage === 'video-submit');
        return {
            title: 'Google từ chối ảnh đầu vào theo kiểm tra sở hữu trí tuệ (IP)',
            stage: 'Kiểm tra kết quả tạo video', code: code || 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED',
            httpStatus: statusResponse.status ?? null, rpc: statusResponse.rpc || statusFailure?.rpc || 'jwpduf',
            model: submission?.model || job.params?.videoModel || null,
            failedSubmissions: failures.length,
            evidence: `${statusResponse.publicCode || 'PUBLIC_ERROR_IP_INPUT_IMAGE'}${statusResponse.reason ? '; ' + statusResponse.reason : ''}. Google đã nhận yêu cầu tạo video rồi báo từ chối ảnh khi kiểm tra kết quả.`,
            hypothesis: null,
            nextStep: 'Chọn ảnh đầu vào khác rồi tạo lại. IP trong mã lỗi này là sở hữu trí tuệ; chưa có căn cứ kết luận ảnh vi phạm quyền của ai.'
        };
    }
    const envelope = /^FLOW_RPC_E_\d+$/.test(String(code)) || /FLOW_RPC_E_\d+/.test(job.error || '');
    const experimental = events.some(e => e.stage === 'video-submit' && e.experimental) || job.params?.videoModel === 'veo_3_1_t2v_lite_4s';
    return {
        title: envelope ? 'Flow từ chối RPC tạo video; chưa có nguyên nhân cụ thể' : job.errorCategory === 'authentication' ? 'Lỗi xác thực tài khoản' : job.errorCategory === 'captcha' ? 'Lỗi ở bước captcha' : 'Tác vụ gặp lỗi',
        stage: latest ? 'Gửi yêu cầu tạo video lên Flow' : 'Xem diễn biến và phản hồi bên dưới',
        code: code || 'Không có mã lỗi', httpStatus: response.status ?? null,
        rpc: latest?.rpc || response.rpc || null,
        model: latest?.model || job.params?.videoModel || job.params?.imageModel || null,
        failedSubmissions: failures.length,
        evidence: envelope ? 'Google trả envelope lỗi, không cung cấp mô tả nguyên nhân. HTTP 200 (nếu có) chỉ là lớp vận chuyển, không phải tạo video thành công.' : job.error,
        hypothesis: envelope && experimental ? 'Model Veo 4s đang thử nghiệm có thể không được hỗ trợ; đây là giả thuyết, chưa được Google xác nhận.' : null,
        nextStep: envelope ? 'Đối chiếu cùng tài khoản với model Veo 8s chuẩn. Không đủ căn cứ kết luận captcha, cookie hoặc RAM gây lỗi.' : 'Đối chiếu mã lỗi, phản hồi gốc và log theo thời điểm bên dưới.'
    };
};
