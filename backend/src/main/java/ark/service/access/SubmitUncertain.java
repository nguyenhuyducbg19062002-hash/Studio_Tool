package ark.service.access;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.util.Locale;

import javax.net.ssl.SSLHandshakeException;

import ark.integration.ProviderError;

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

    /**
     * Yêu cầu chắc chắn chưa tới máy chủ (không nối được, không phân giải được tên, bắt tay hỏng): gửi lại an toàn. Chỉ xét ngoại lệ mạng
     * của Java, không bao giờ xét chữ nhà cung cấp trả về.
     */
    public static boolean notSent(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SubmitUncertain || t instanceof ProviderError) return false;
            if (t instanceof ConnectException || t instanceof HttpConnectTimeoutException || t instanceof UnknownHostException
                    || t instanceof UnresolvedAddressException || t instanceof NoRouteToHostException || t instanceof SSLHandshakeException) return true;
            // tường lửa chặn cổng: Java không có lớp riêng
            if (t instanceof SocketException && String.valueOf(t.getMessage()).toLowerCase(Locale.ROOT).contains("permission denied")) return true;
        }
        return false;
    }

    /** Lỗi lúc gửi mà không phải lời từ chối rõ ràng, cũng không chắc là chưa tới nơi. */
    public static boolean unclear(Exception e) {
        if (e instanceof SubmitUncertain) return true;
        if (e instanceof ProviderError p) return !p.refused();
        if (e instanceof InterruptedException || e instanceof IllegalArgumentException || e instanceof IllegalStateException) return false;
        return (e instanceof IOException || e instanceof RuntimeException) && !notSent(e);
    }
}
