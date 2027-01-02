package ark.integration.api888;

import java.io.IOException;

/**
 * Lỗi HTTP từ 888API (888api.xin). status: 400/422 sai tham số (REFERENCE_MISSING, REFERENCE_UNREADABLE…),
 * 401/403 key sai / không có quyền model, 402 hết số dư, 404/410 không có task, 429 chậm lại (Retry-After), 5xx lỗi máy chủ.
 */
public class Api888Exception extends IOException implements ark.integration.ProviderError {
    private final int status;
    private final String code;
    private final Integer retryAfterSeconds;

    public Api888Exception(int status, String code, String message, Integer retryAfterSeconds) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public int status() {
        return status;
    }

    /** Mã lỗi máy chủ trả về (vd REFERENCE_UNREADABLE), có thể null. */
    public String code() {
        return code;
    }

    public Integer retryAfterSeconds() {
        return retryAfterSeconds;
    }

    /** Hết số dư / hạn mức key (402 hoặc thông báo "quota is not enough"). */
    public boolean quota() {
        if (status == 402) return true;
        // 5xx / 429 mang chữ "quota" thường là lỗi của dịch vụ phía sau 888API (vd OpenAI "insufficient_quota") – tài khoản 888API
        // vẫn còn tiền → không coi là hết tiền (trước đây tắt nhầm tài khoản, ảnh FAILED không thử lại)
        if (status >= 500 || status == 429) return false;
        String m = (getMessage() + " " + code).toLowerCase(java.util.Locale.ROOT);
        return m.contains("quota") || m.contains("余额") || m.contains("insufficient");
    }

    private static final java.util.regex.Pattern NOT_CREATED = java.util.regex.Pattern.compile(
            "REFERENCE_UNREADABLE|REFERENCE_PREPARE_FAILED|RELAY_BUSY|RELAY_UNAVAILABLE|MODEL_RETIRED|MODEL_NOT_FOUND", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Cả 5xx mà mã lỗi nói rõ chưa tạo việc (888API bận đọc ảnh, không đọc được ảnh, model đã gỡ). */
    @Override
    public boolean refused() {
        return ark.integration.ProviderError.refused(status) || NOT_CREATED.matcher(code + " " + getMessage()).find();
    }

    @Override
    public String toString() {
        return "888API HTTP " + status + (code != null && !code.isBlank() && !getMessage().contains(code) ? " " + code : "") + ": " + getMessage();
    }
}
