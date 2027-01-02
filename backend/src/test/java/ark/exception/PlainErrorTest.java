package ark.exception;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ark.exception.PlainError.Sent;

/** Câu lỗi cho người dùng: đã gửi chưa, có mất tiền không, làm gì tiếp; không lọt tên lớp Java hay mã HTTP. */
class PlainErrorTest {
    @ParameterizedTest
    @ValueSource(strings = {"java.net.ConnectException", "Hết 3 lần thử: java.net.ConnectException", "HTTP/1.1 header parser received no bytes",
            "HTTP 500 [InternalServiceError]: loi may chu", "888API HTTP 503: no available channel", "Connection reset", "request timed out",
            "Tải file lỗi HTTP 502", "could not execute statement [Check constraint violation", "java.lang.NullPointerException",
            "HTTP 400 [InvalidParameter]: the parameter duration is not valid (request id: 0217)"})
    void technicalTextNeverReachesTheUser(String raw) {
        for (Sent s : Sent.values()) {
            PlainError.Text t = PlainError.of(raw, s, "clip", false);
            assertNotNull(t, raw);
            String all = t.line();
            assertFalse(all.matches("(?s).*(java\\.|Exception|HTTP \\d|header parser|request id|InternalService|statement).*"), all);
            assertFalse(t.hint().isBlank());
        }
    }

    @Test
    void saysWhetherItCostMoneyAndWhatToDo() {
        assertTrue(PlainError.of("java.net.ConnectException", Sent.NO, "clip", false).hint().contains("chưa tốn tiền"));
        assertTrue(PlainError.of("Connection reset", Sent.YES, "clip", false).hint().contains("Lấy tiếp"));
        assertTrue(PlainError.of("Connection reset", Sent.NO, "clip", true).hint().contains("tự thử lại"));
    }

    /** Nhà cung cấp báo chính việc đó hỏng: không khuyên kiểm tra mạng, nói lý do của họ. */
    @ParameterizedTest
    @ValueSource(strings = {"Task không thành công: failed – InternalError: hong gia", "Hết 3 lần thử: " + PlainError.JOB_FAILED + "InternalError: hong gia"})
    void aJobTheProviderFailedIsNotANetworkProblem(String raw) {
        for (Sent s : Sent.values()) {
            String all = PlainError.of(raw, s, "video", false).line();
            assertTrue(all.contains("Bên cung cấp") && all.contains("hong gia") && !all.contains("Kiểm tra mạng") && !all.contains("InternalError"), all);
        }
    }

    @Test
    void ordinaryVietnameseMessagesAreLeftAlone() {
        for (String s : new String[] {null, "", "Chưa nhập API key", "Chờ ảnh: CHAR-A", "BOTSD: gửi quá nhanh (429) – chờ 30s rồi gửi lại"}) {
            assertNull(PlainError.of(s, Sent.NO, "clip", false), s);
        }
    }

    /** Lời từ chối của nhà cung cấp có chữ giống lỗi mạng thì vẫn là lời từ chối. */
    @org.junit.jupiter.api.Test
    void aProviderAnswerIsNotALostConnection() {
        PlainError.Text t = PlainError.of("HTTP 403 [AccessDenied]: Permission denied for this model", PlainError.Sent.NO, "clip", false);
        assertFalse(t != null && t.line().toLowerCase().contains("mất mạng"), String.valueOf(t));
    }
}
