package ark.service.access;

/**
 * Đã gửi việc tốn tiền mà không biết nhà cung cấp nhận chưa (đứt mạng giữa chừng, lỗi 5xx, trả lời thiếu mã, không lưu được mã).
 * Không bao giờ tự gửi lại: dừng và để người dùng xem lịch sử bên đó.
 */
public final class SubmitUncertain extends IllegalStateException {
    /**
     * @param who    nhà cung cấp, vd "BytePlus"
     * @param where  chỗ xem lịch sử
     * @param detail chi tiết kỹ thuật, chỉ vào log
     */
    public static SubmitUncertain of(String who, String where, Object detail) {
        return new SubmitUncertain("Chưa chắc " + who + " đã nhận clip – có thể đã tính tiền, app không tự gửi lại. Xem " + where
                + ": chưa thấy thì bấm “Tạo lại” để gửi mới.", detail);
    }

    /** Như {@link #of} cho ảnh. */
    public static SubmitUncertain image(String who, Object detail) {
        return new SubmitUncertain("Chưa chắc " + who + " đã tạo ảnh này – có thể đã tính tiền, app không tự gửi lại. Xem lịch sử bên đó, "
                + "chưa thấy thì bấm “Tạo lại”.", detail);
    }

    private final String detail;

    public SubmitUncertain(String message, Object detail) {
        super(message, detail instanceof Throwable t ? t : null);
        this.detail = String.valueOf(detail);
    }

    public String detail() {
        return detail;
    }

    /** Yêu cầu chắc chắn chưa tới máy chủ (không nối được, không phân giải được tên, bắt tay hỏng): gửi lại an toàn. */
    public static boolean notSent(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SubmitUncertain) return false;
            String m = String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT);
            if (t instanceof java.net.ConnectException || t instanceof java.net.http.HttpConnectTimeoutException
                    || t instanceof java.net.UnknownHostException || t instanceof java.nio.channels.UnresolvedAddressException
                    || t instanceof java.net.NoRouteToHostException || t instanceof javax.net.ssl.SSLHandshakeException
                    || m.contains("terminated the handshake") || m.contains("permission denied") || m.contains("connection refused")) {
                return true;
            }
        }
        return false;
    }
}
