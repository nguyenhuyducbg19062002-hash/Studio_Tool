package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** 18/12/2026: lỗi mạng khi tạo ảnh 888API (GOAWAY, đứt bắt tay, VPN bật tắt) — nghỉ rồi gửi lại; chưa tới máy chủ thì không tính lần thử. */
class ImageNetworkErrorTest {

    @Test
    void notSentErrorsAreFreeToRetry() {
        assertEquals(ScriptImageRunner.Network.NOT_SENT, ImageErrorPolicy.network(new javax.net.ssl.SSLHandshakeException("Remote host terminated the handshake")));
        assertEquals(ScriptImageRunner.Network.NOT_SENT, ImageErrorPolicy.network(new java.net.ConnectException("Connection refused")));
        assertEquals(ScriptImageRunner.Network.NOT_SENT, ImageErrorPolicy.network(new java.net.http.HttpConnectTimeoutException("HTTP connect timed out")));
        assertEquals(ScriptImageRunner.Network.NOT_SENT, ImageErrorPolicy.network(new IOException("wrap", new java.net.SocketException("Permission denied: no further information"))));
    }

    @Test
    void cutMidRequestMayHaveBeenMade() {
        assertEquals(ScriptImageRunner.Network.MAYBE_SENT, ImageErrorPolicy.network(new IOException("/192.168.1.217:49191: GOAWAY received")));
        assertEquals(ScriptImageRunner.Network.MAYBE_SENT, ImageErrorPolicy.network(new java.net.SocketException("Connection reset")));
        assertEquals(ScriptImageRunner.Network.MAYBE_SENT, ImageErrorPolicy.network(new java.net.http.HttpTimeoutException("request timed out")));
    }

    @Test
    void otherErrorsAreNotNetwork() {
        assertEquals(ScriptImageRunner.Network.NONE, ImageErrorPolicy.network(new IllegalStateException("Chưa có prompt")));
        assertEquals(ScriptImageRunner.Network.NONE, ImageErrorPolicy.network(new RuntimeException("Java heap space")));
    }
}
