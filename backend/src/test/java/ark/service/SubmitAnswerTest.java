package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.sun.net.httpserver.HttpServer;

import ark.integration.botsd.BotsdException;
import ark.integration.byteplus.ArkException;
import ark.integration.flow.FlowException;
import ark.integration.oneroute.OneRouteClient;
import ark.service.access.SubmitUncertain;
import ark.service.access.WorkGate;

/** Trả lời nào lúc gửi là "chắc chắn chưa nhận", trả lời nào là "có thể đã nhận". */
class SubmitAnswerTest {
    /** Trang Tạo ảnh / Tạo video: job chỉ được báo "chưa tốn tiền" khi bên kia từ chối rõ ràng. */
    @Test
    void jobRemembersWhatMayHaveBeenSent() {
        assertEquals(true, maybe(new BotsdException(200, "không phải JSON", null)));
        assertEquals(true, maybe(new ArkException(408, null, "Request Timeout", null)));
        assertEquals(true, maybe(new ArkException(524, null, "timeout", null)));
        assertEquals(true, maybe(new FlowException("FLOW_RPC_EMPTY", 200, "trống")));
        assertEquals(true, maybe(new FlowException("NO_VIDEO_ID", 0, "không có mã")));
        assertEquals(true, maybe(new IOException("API không trả về ảnh nào")));
        assertEquals(false, maybe(new ArkException(403, null, "Permission denied", null)));
        assertEquals(false, maybe(new FlowException("PUBLIC_ERROR_UNSAFE_GENERATION", 0, "chặn")));
        assertEquals(false, maybe(new java.net.ConnectException("Connection refused")));
    }

    /** Chữ của nhà cung cấp không bao giờ được hiểu thành mất mạng. */
    @Test
    void providerWordsAreNotANetworkFailure() {
        assertEquals(false, SubmitUncertain.notSent(new ArkException(403, "AccessDenied", "Permission denied for this model", null)));
        assertEquals(false, SubmitUncertain.notSent(new IOException("lỗi khi gửi", new BotsdException(503, "Connection refused", null))));
        assertEquals(false, SubmitUncertain.notSent(new IOException("Chưa hỏi được: Connection refused")));
        assertEquals(true, SubmitUncertain.notSent(new IOException("gửi", new java.net.ConnectException("x"))));
        assertEquals(true, SubmitUncertain.notSent(new java.net.SocketException("Permission denied: connect")));
        assertEquals(true, SubmitUncertain.notSent(new javax.net.ssl.SSLHandshakeException("Remote host terminated the handshake")));
    }

    private static boolean maybe(Exception e) {
        WorkGate gate = new WorkGate();
        gate.open();
        JobContext ctx = new JobContext("j", "video", "t", Instant.now(), gate, (id, paid, links) -> {});
        assertThrows(Exception.class, () -> ctx.send(() -> {
            throw e;
        }));
        return ctx.isMaybeSent();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"200|<html>ok</html>|true", "200|{}|true", "408|<html>x</html>|true", "502|x|true",
            "403|{\"error\":{\"message\":\"Permission denied\"}}|false", "200|{\"error\":{\"message\":\"model closed\"}}|false"})
    void oneRouteClip(int status, String body, boolean unclear) throws Exception {
        HttpServer h = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        h.createContext("/", x -> {
            try (x) {
                x.getRequestBody().readAllBytes();
                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                x.sendResponseHeaders(status, b.length);
                x.getResponseBody().write(b);
            }
        });
        h.start();
        try {
            OneRouteClient c = new OneRouteClient("http://127.0.0.1:" + h.getAddress().getPort(), "k");
            Exception e = assertThrows(Exception.class, () -> ClipRunnerOneRoute.submit(c, Map.of("model", "m")));
            assertEquals(unclear, e instanceof SubmitUncertain, e.toString());
        } finally {
            h.stop(0);
        }
    }
}
