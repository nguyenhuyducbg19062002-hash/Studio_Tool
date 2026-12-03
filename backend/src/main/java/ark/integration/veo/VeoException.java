package ark.integration.veo;

/**
 * Lỗi Veo đã chuẩn hoá cho VeoErrorPolicy (từ lỗi Google Flow – xem VeoClipRunner.toVeo).
 * <ul>
 * <li>status = HTTP status khi engine từ chối request (400 tham số sai, 404 job không còn…), 0 nếu lỗi nằm trong kết quả job;</li>
 * <li>code = mã lỗi của engine / Google Flow (ALL_ACCOUNTS_UNAVAILABLE, PUBLIC_ERROR_…, INVALID_VIDEO_MODEL…);</li>
 * <li>retryable = engine báo lỗi tạm thời (Flow bận…); account = lỗi tài khoản (đăng nhập, hết credit, hết quota).</li>
 * </ul>
 */
public class VeoException extends RuntimeException {
    private final int status;
    private final String code;
    private final boolean retryable;
    private final boolean account;

    public VeoException(int status, String code, String message, boolean retryable, boolean account) {
        super(message);
        this.status = status;
        this.code = code == null ? "" : code;
        this.retryable = retryable;
        this.account = account;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public boolean retryable() {
        return retryable;
    }

    /** Lỗi tài khoản Google (không phải lỗi nội dung). */
    public boolean account() {
        return account;
    }
}
