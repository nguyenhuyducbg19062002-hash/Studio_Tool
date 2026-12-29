package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import ark.desktop.DesktopShell;

/** API GitHub hết lượt (403) → đọc trang Releases; trang cũng lỗi → thông báo dễ hiểu. Dùng máy chủ giả, không gọi mạng. */
class UpdateRateLimitTest {
    private static final String SHA = "8856DD7166d09fff6e08fec1d014c0da8a195c9c9604e17be52c029d485a9a39";
    private HttpServer server;
    private String base;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        server.start();
        reply("/api", 403, "{\"message\":\"API rate limit exceeded\"}");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void reply(String path, int code, String body) {
        server.createContext(path, x -> {
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("X-RateLimit-Reset", "1798534600");
            boolean head = x.getRequestMethod().equals("HEAD");
            if (head) x.getResponseHeaders().add("Content-Length", String.valueOf(b.length));
            x.sendResponseHeaders(code, head ? -1 : b.length);
            if (!head) x.getResponseBody().write(b);
            x.close();
        });
    }

    private UpdateService service() {
        return new UpdateService(new ObjectMapper(), new StaticListableBeanFactory().getBeanProvider(DesktopShell.class),
                "o/r", base + "/api", base + "/o/r/releases/download/", base + "/o/r");
    }

    private static String row(String href, String sha) {
        return "<li class=\"Box-row\"><a href=\"" + href + "\">x</a>" + (sha == null ? "" : "<span>sha256:" + sha + "</span>") + "</li>";
    }

    @Test
    void fallsBackToReleasePageWhenApiIsRateLimited() throws Exception {
        server.createContext("/o/r/releases/latest", x -> {
            x.getResponseHeaders().add("Location", "/o/r/releases/tag/v99.1.2");
            x.sendResponseHeaders(302, -1);
            x.close();
        });
        reply("/o/r/releases/tag/v99.1.2", 200, "ok");
        reply("/o/r/releases/expanded_assets/v99.1.2", 200,
                row("/o/r/releases/download/v99.1.2/StudioTool-Setup-99.1.2.exe", SHA));
        reply("/o/r/releases/download/v99.1.2/StudioTool-Setup-99.1.2.exe", 200, "12345");

        var s = service().check();

        assertEquals("99.1.2", s.latest());
        assertTrue(s.available());
        assertEquals(5, s.size());
        assertEquals(base + "/o/r/releases/tag/v99.1.2", s.pageUrl());
    }

    @Test
    void explainsLimitWhenPageFailsToo() {
        reply("/o/r/releases/latest", 503, "");
        String msg = assertThrows(IOException.class, () -> service().check()).getMessage();
        assertTrue(msg.contains("tạm giới hạn"), msg);
        assertFalse(msg.contains("403"), msg);
        assertTrue(UpdateService.limitMessage("1798534600", ZoneId.of("Asia/Ho_Chi_Minh")).contains("sau 15:56"));
        assertTrue(UpdateService.limitMessage(null, ZoneId.of("UTC")).contains("ít phút nữa"));
    }

    @Test
    void onlyAcceptsSetupOfThisRepoWithDigest() {
        URI repo = URI.create("https://github.com/o/r");
        String prefix = UpdateService.defaultPrefix("o/r");
        String good = "/o/r/releases/download/v2.1.73/StudioTool-Setup-2.1.73.exe";
        var r = ReleasePageReader.parseAssets(row(good, SHA), "v2.1.73", repo, prefix);
        assertEquals("https://github.com" + good, r.downloadUrl());
        assertEquals(SHA.toLowerCase(), r.sha256());
        assertNull(ReleasePageReader.parseAssets(row(good, null), "v2.1.73", repo, prefix));
        assertNull(ReleasePageReader.parseAssets(row("https://evil.example" + good, SHA), "v2.1.73", repo, prefix));
        assertNull(ReleasePageReader.parseAssets(row("/x/y/releases/download/v2.1.73/StudioTool-Setup-2.1.73.exe", SHA), "v2.1.73", repo, prefix));
    }
}
