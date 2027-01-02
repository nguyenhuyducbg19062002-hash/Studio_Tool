package ark.integration.vipprompt;

import java.io.IOException;
import java.util.Locale;

/**
 * Lỗi HTTP từ Vipprompt / 狼帧 (vipprompt.cn). Theo tài liệu /api-docs/unified mục 10: 401 key sai, 402 hết 积分,
 * 403 quyền / nhóm model / hạn mức lưu trữ, 404 không có model / task, 409 trùng X-LF-Task-ID khác nội dung,
 * 413 quá cỡ, 415 / 422 tải ảnh sai định dạng / sai mã băm, 429 quá nhanh (Retry-After), 5xx lỗi máy chủ.
 */
public class VippromptException extends IOException implements ark.integration.ProviderError {
    private final int status;
    private final Integer retryAfterSeconds;

    public VippromptException(int status, String message, Integer retryAfterSeconds) {
        super(message);
        this.status = status;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public int status() {
        return status;
    }

    public Integer retryAfterSeconds() {
        return retryAfterSeconds;
    }

    /** Hết 积分 (điểm) trong tài khoản. */
    public boolean quota() {
        String m = String.valueOf(getMessage()).toLowerCase(Locale.ROOT);
        return status == 402 || m.contains("余额不足") || m.contains("积分不足") || m.contains("insufficient");
    }

    /** Bị chặn vì nội dung (gửi lại y nguyên vẫn bị chặn). */
    public boolean moderation() {
        String m = String.valueOf(getMessage()).toLowerCase(Locale.ROOT);
        return m.contains("安全检查") || m.contains("敏感") || m.contains("违规") || m.contains("审核") || m.contains("moderation")
                || m.contains("content_policy") || m.contains("sensitive");
    }

    @Override
    public boolean refused() {
        return ark.integration.ProviderError.refused(status);
    }

    @Override
    public String toString() {
        return "Vipprompt HTTP " + status + ": " + getMessage();
    }
}
