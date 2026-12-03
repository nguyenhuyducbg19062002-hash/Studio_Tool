package ark.integration.flow;

/**
 * Lỗi khi gọi Google Flow.
 * <ul>
 * <li>code: mã Google (PUBLIC_ERROR_…), "401" (cookie hết hạn), "FLOW_RPC_E_n" (Google từ chối tạm thời), "HTTP_nnn"…;</li>
 * <li>kind: loại lỗi để quyết định thử lại / đổi tài khoản / báo lỗi nội dung (xem {@link FlowErrors}).</li>
 * </ul>
 */
public class FlowException extends RuntimeException {
    private final String code;
    private final int httpStatus;
    private final FlowErrors.Kind kind;

    public FlowException(String code, int httpStatus, String message) {
        super(message);
        this.code = code == null ? "" : code;
        this.httpStatus = httpStatus;
        this.kind = FlowErrors.kind(this.code, httpStatus, message);
    }

    public String code() {
        return code;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public FlowErrors.Kind kind() {
        return kind;
    }

    /** Cookie hết hạn / chưa đăng nhập. */
    public boolean expired() {
        return kind == FlowErrors.Kind.AUTHENTICATION;
    }

    public boolean retryable() {
        return kind == FlowErrors.Kind.BUSY || kind == FlowErrors.Kind.CAPTCHA || kind == FlowErrors.Kind.NETWORK;
    }
}
