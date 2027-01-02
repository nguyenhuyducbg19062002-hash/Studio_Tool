package ark.integration.oneroute;

import java.io.IOException;
import java.util.Locale;

/**
 * Lỗi HTTP từ 1Route (1route.dev). 401 key sai, 403 INSUFFICIENT_BALANCE / API_KEY_QUOTA_EXHAUSTED (hết tiền / hạn mức key),
 * 404 không có task, 409 chưa xong / không huỷ được, 410 kết quả hết hạn, 429 quá hạn mức đồng thời, 5xx lỗi máy chủ.
 */
public class OneRouteException extends IOException implements ark.integration.ProviderError {
    private final int status;
    private final String code;
    private final Integer retryAfterSeconds;

    public OneRouteException(int status, String code, String message, Integer retryAfterSeconds) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public Integer retryAfterSeconds() {
        return retryAfterSeconds;
    }

    /** Hết số dư tài khoản / hạn mức key. */
    public boolean quota() {
        String m = (getMessage() + " " + code).toLowerCase(Locale.ROOT);
        return status == 402 || m.contains("insufficient_balance") || m.contains("quota_exhausted") || m.contains("余额不足")
                || m.contains("insufficient balance") || m.contains("额度已用完");
    }

    /** Bị chặn vì nội dung (không gửi lại y nguyên). */
    public boolean moderation() {
        String m = (getMessage() + " " + code).toLowerCase(Locale.ROOT);
        // invalid_prompt (24/12/2026): OpenAI từ chối prompt "The request could not be processed…" – gửi lại y nguyên vẫn bị từ chối
        return m.contains("moderation") || m.contains("content_policy") || m.contains("contentmoderation") || m.contains("invalid_prompt");
    }

    @Override
    public boolean refused() {
        return ark.integration.ProviderError.refused(status);
    }

    @Override
    public String toString() {
        return "1Route HTTP " + status + (code != null && !code.isBlank() && !getMessage().contains(code) ? " " + code : "") + ": " + getMessage();
    }
}
