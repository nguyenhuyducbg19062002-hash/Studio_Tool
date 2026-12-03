// Turns a failed generation into something a person can act on: what kind of problem
// it is, the exact Google code / reason, and what to change. Only codes and reasons
// Google actually returned are interpreted; anything unknown is shown verbatim.
const flowError = require('./flowError');
const accountPool = require('./accountPool');
const PUBLIC_CODES = {
    PUBLIC_ERROR_UNSAFE_GENERATION: { title: 'Google chặn nội dung theo chính sách an toàn', hint: 'Sửa prompt của cảnh: bỏ hoặc thay tên người thật / nghệ sĩ / thương hiệu, mô tả bạo lực, nội dung nhạy cảm; nếu dùng ảnh tham chiếu thì kiểm tra cả ảnh.' },
    PUBLIC_ERROR_IP_INPUT_IMAGE: { title: 'Google từ chối ảnh đầu vào (sở hữu trí tuệ)', hint: 'Đổi ảnh tham chiếu của cảnh này (ảnh giống nhân vật / logo / tác phẩm có bản quyền hoặc người nổi tiếng). Prompt có thể giữ nguyên.' },
    PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED: { title: 'Google chặn vì khuôn mặt giống người nổi tiếng', hint: 'Thường do ẢNH THAM CHIẾU nhân vật (ảnh @CHAR) trông giống một người nổi tiếng có thật, ít khi do chữ trong prompt. Thử tạo lại cảnh không gắn ảnh: qua được thì lỗi ở ảnh → tạo lại ảnh nhân vật đó với nét mặt đời thường, riêng biệt hơn (tuổi, nốt ruồi, tàn nhang, mũi/lông mày khác), bớt kiểu ảnh tạp chí; rồi tạo lại các cảnh có nhân vật đó. Không qua thì xem prompt có tên người thật / "giống diễn viên…" không.' },
    PUBLIC_ERROR_UNUSUAL_ACTIVITY: { title: 'Google tạm chặn do gửi quá dồn dập', hint: 'Không cần sửa prompt. Chờ 1–2 phút rồi thử lại, hoặc giảm số luồng.' },
    PUBLIC_ERROR_DAILY_QUOTA_REACHED: { title: 'Tài khoản hết lượt tạo trong ngày', hint: 'Không cần sửa prompt. Tạo lại bằng tài khoản khác hoặc chờ sang ngày.' }
};
// Words that may appear in Google's reason code; matched literally against what Google returned.
const REASONS = [
    [/IP_PROHIBITED|COPYRIGHT|TRADEMARK/, 'liên quan sở hữu trí tuệ / bản quyền / thương hiệu'],
    [/CELEBRITY|PROMINENT|PUBLIC_FIGURE|FAMOUS|ARTIST/, 'liên quan người nổi tiếng / nghệ sĩ'],
    [/CHILD|MINOR/, 'liên quan trẻ em'],
    [/SEXUAL|NUDITY|EXPLICIT/, 'nội dung tình dục / khỏa thân'],
    [/VIOLEN|GORE|BLOOD|WEAPON/, 'bạo lực / máu me / vũ khí'],
    [/HATE|HARASS/, 'thù ghét / quấy rối'],
    [/DANGEROUS|SELF_HARM|DRUG/, 'hành vi nguy hiểm / tự hại / chất cấm'],
    [/PERSON|PEOPLE|FACE|REAL_PERSON/, 'liên quan người thật / khuôn mặt']
];
function codes(error) {
    const response = error?.googleResponse || {};
    const text = `${error?.code || ''} ${error?.message || error?.error || ''} ${error?.rawError || ''}`;
    const publicCode = response.publicCode || text.match(/PUBLIC_ERROR_[A-Z_]+/)?.[0] || null;
    const reason = response.reason || text.match(/PUBLIC_ERROR_[A-Z_]+;\s*([A-Z0-9_]+)/)?.[1] || null;
    return { publicCode, reason };
}
function explain(error) {
    if (!error) return null;
    const { publicCode, reason } = codes(error);
    const kind = flowError.kind(error);
    if (kind === 'cancelled') return { category: 'cancelled', title: 'Đã dừng', hint: '', publicCode, reason };
    const known = publicCode ? PUBLIC_CODES[publicCode] : null;
    const reasonText = reason ? REASONS.find(([pattern]) => pattern.test(reason))?.[1] : null;
    const account = accountPool.issue(error);
    let category = 'other', title, hint;
    if (error.code === 'FLOW_VIDEO_POLICY_REJECTED' || publicCode === 'PUBLIC_ERROR_UNSAFE_GENERATION' || error.code === 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED' || publicCode === 'PUBLIC_ERROR_IP_INPUT_IMAGE' || publicCode === 'PUBLIC_ERROR_PROMINENT_PEOPLE_FILTER_FAILED') {
        category = 'content';
        ({ title, hint } = PUBLIC_CODES[publicCode] || PUBLIC_CODES[error.code === 'FLOW_VIDEO_INPUT_IMAGE_IP_REJECTED' ? 'PUBLIC_ERROR_IP_INPUT_IMAGE' : 'PUBLIC_ERROR_UNSAFE_GENERATION']);
    } else if (account) {
        category = 'account'; title = accountPool.LABELS[account];
        hint = 'Lỗi của tài khoản, không phải của prompt. Cảnh được chuyển sang tài khoản khác nếu lượt chạy có nhiều tài khoản; nếu không, sửa tài khoản (đồng bộ cookie / check credit) rồi thử lại.';
    } else if (['busy', 'rpc', 'captcha', 'quota', 'internal'].includes(kind) || error.retryable) {
        category = 'temporary'; title = known?.title || 'Google tạm thời từ chối / bận';
        hint = known?.hint || 'Không cần sửa prompt. Thử lại sau ít phút.';
    } else if (known) {
        category = 'other'; ({ title, hint } = known);
    } else if (publicCode) {
        title = `Google trả mã ${publicCode}`; hint = 'Mã này chưa có giải thích trong app. Xem phản hồi gốc ở nút Chi tiết; nếu nghi do nội dung thì thử sửa prompt.';
    } else {
        title = 'Tác vụ lỗi'; hint = 'Xem mã lỗi và phản hồi gốc ở nút Chi tiết.';
    }
    if (reasonText) hint = `Lý do Google ghi: ${reason} (${reasonText}). ${hint}`;
    else if (reason) hint = `Lý do Google ghi: ${reason}. ${hint}`;
    return { category, title, hint, publicCode, reason };
}
module.exports = { explain, codes, PUBLIC_CODES };
