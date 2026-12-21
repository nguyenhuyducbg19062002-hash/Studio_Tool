package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

/** Proxy riêng từng tài khoản Muse: tách chuỗi proxy khi dán + cổng chuyển tiếp gắn mật khẩu. */
class MuseProxyRelayTest {

    @Test
    void parsesCommonForms() {
        var a = MuseProxyRelay.parse("45.12.3.4:8080");
        assertEquals("45.12.3.4", a.host());
        assertEquals(8080, a.port());
        assertNull(a.user());
        var b = MuseProxyRelay.parse("us.proxy.net:12345:user1:p@ss");
        assertEquals("user1", b.user());
        assertEquals("p@ss", b.pass());
        var c = MuseProxyRelay.parse("http://user2:pw@1.2.3.4:3128");
        assertEquals("user2", c.user());
        assertEquals(3128, c.port());
        assertEquals("socks5", MuseProxyRelay.parse("socks5://1.2.3.4:1080").scheme());
        // không nhầm email / link OTP / cookie
        assertNull(MuseProxyRelay.parse("magicqkp6dnn@tuan89.site"));
        assertNull(MuseProxyRelay.parse("https://tuan89.site/?email=magicqkp6dnn%40tuan89.site"));
        assertNull(MuseProxyRelay.parse("hatch_sess=abcdef"));
    }

    @Test
    void importLineWithProxy() {
        var rows = MuseAccounts.parse("magicqkp6dnn@tuan89.site | https://tuan89.site/?email=magicqkp6dnn%40tuan89.site | 1.2.3.4:8000:u:p\n"
                + "cool3d0z6x7m@tuan89.site | https://tuan89.site/?email=cool3d0z6x7m%40tuan89.site\n");
        assertEquals(2, rows.size());
        assertEquals("magicqkp6dnn@tuan89.site", rows.get(0).email());
        assertEquals("https://tuan89.site/?email=magicqkp6dnn%40tuan89.site", rows.get(0).otpUrl());
        assertEquals("1.2.3.4:8000:u:p", rows.get(0).proxy());
        assertNull(rows.get(0).cookie());
        assertNull(rows.get(1).proxy());
    }

    @Test
    void relayAddsProxyAuthorization() throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();
        try (ServerSocket upstream = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
            Thread t = new Thread(() -> {
                try (Socket s = upstream.accept()) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
                    StringBuilder b = new StringBuilder();
                    for (String l; (l = r.readLine()) != null && !l.isEmpty();) b.append(l).append('\n');
                    seen.set(b.toString());
                    s.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                    s.getOutputStream().flush();
                } catch (Exception ignored) {
                    // test
                }
            });
            t.start();
            String arg = MuseProxyRelay.chromeArg("localhost:" + upstream.getLocalPort() + ":alice:secret");
            assertTrue(arg.startsWith("http://127.0.0.1:"), arg);
            int port = Integer.parseInt(arg.substring(arg.lastIndexOf(':') + 1));
            try (Socket c = new Socket(InetAddress.getLoopbackAddress(), port)) {
                OutputStream o = c.getOutputStream();
                o.write("CONNECT muse.ai:443 HTTP/1.1\r\nHost: muse.ai:443\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                o.flush();
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.ISO_8859_1));
                assertTrue(r.readLine().contains("200"));
            }
            t.join(5000);
        }
        String auth = "Basic " + Base64.getEncoder().encodeToString("alice:secret".getBytes(StandardCharsets.UTF_8));
        assertTrue(seen.get().startsWith("CONNECT muse.ai:443 HTTP/1.1\n"), seen.get());
        assertTrue(seen.get().contains("Proxy-Authorization: " + auth), seen.get());
    }

    @Test
    void noAuthProxyIsPassedStraight() throws Exception {
        assertEquals("http://1.2.3.4:8080", MuseProxyRelay.chromeArg("1.2.3.4:8080"));
        assertEquals("socks5://1.2.3.4:1080", MuseProxyRelay.chromeArg("socks5://1.2.3.4:1080"));
    }
}
