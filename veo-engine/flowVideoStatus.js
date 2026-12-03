// Chỉ đọc trạng thái của đúng media đang được theo dõi, không suy đoán từ e,4.
function checkVideoFailure(response, videoId) {
    const rows = Array.isArray(response?.[2]) ? response[2] : [];
    const row = rows.find(item => Array.isArray(item) && item[0] === videoId);
    const status = row?.[5]?.[8];
    if (!Array.isArray(status) || status[0] !== 4) return;
    const publicCode = status[1]?.[1];
    const reason = status[2]?.[0];
    const inputImageIp = publicCode === 'PUBLIC_ERROR_IP_INPUT_IMAGE';
    const policy = publicCode === 'PUBLIC_ERROR_UNSAFE_GENERATION';
    const message = inputImageIp
        ? 'Google Flow từ chối ảnh đầu vào theo kiểm tra sở hữu trí tuệ (IP). Hãy chọn ảnh khác rồi tạo lại.'
        : policy
        ? 'Google Flow báo video có thể vi phạm chính sách. Hãy đổi prompt hoặc ảnh/video nguồn rồi thử lại.'
        : 'Google Flow báo tạo video thất bại. Vui lòng kiểm tra nội dung đầu vào rồi thử lại.';
    const error = new Error(`${message} [${publicCode || 'FLOW_VIDEO_FAILED'}${reason ? '; ' + reason : ''}]`);
    error.code = inputImageIp ? 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED' : policy ? 'FLOW_VIDEO_POLICY_REJECTED' : 'FLOW_VIDEO_FAILED';
    error.retryable = false;
    error.permanent = true;
    error.googleResponse = { stage: 'video-status', rpc: 'jwpduf', videoId, publicCode, reason, data: response };
    throw error;
}
module.exports = { checkVideoFailure };
