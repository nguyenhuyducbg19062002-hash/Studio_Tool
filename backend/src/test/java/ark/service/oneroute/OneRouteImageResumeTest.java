package ark.service.oneroute;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ark.config.Config;
import ark.service.ImageJobMemo;

/** 25/12/2026: ảnh 1Route đã gửi job thì lần thử lại theo dõi tiếp job cũ, không gửi job mới (không tính tiền 2 lần). */
class OneRouteImageResumeTest {
    private HttpServer server;
    private OneRouteService service;
    private final AtomicInteger submits = new AtomicInteger();
    private final AtomicReference<String> polled = new AtomicReference<>();
    @TempDir Path dir;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String png = Base64.getEncoder().encodeToString("PNGDATA".getBytes(StandardCharsets.UTF_8));
        server.createContext("/api/v1/images", ex -> {
            String p = ex.getRequestURI().getPath();
            if ("POST".equals(ex.getRequestMethod())) {
                submits.incrementAndGet();
                ex.getRequestBody().readAllBytes();
                send(ex, 202, "{\"jobId\":\"job_new\",\"phase\":\"queued\"}");
            } else if (p.endsWith("/result")) {
                send(ex, 200, "{\"images\":[{\"base64\":\"" + png + "\"}]}");
            } else {
                polled.set(p.substring(p.lastIndexOf('/') + 1));
                send(ex, 200, "{\"phase\":\"completed\"}");
            }
        });
        server.start();
        Config cfg = mock(Config.class);
        when(cfg.onerouteImageKey()).thenReturn("sk-test");
        service = new OneRouteService(cfg);
        service.imageBaseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static void send(HttpExchange ex, int code, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(code, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }

    static final class Memo implements ImageJobMemo {
        String v;
        Memo(String v) { this.v = v; }
        public String get() { return v; }
        public void set(String value) { v = value; }
    }

    @Test
    void resumesRememberedJobWithoutSubmitting() throws Exception {
        String model = "openai/gpt-image-2";
        String fp = ImageJobMemo.fingerprint(model, "a cat", OneRouteService.openAiSize("16:9", "2K"), List.of());
        Memo memo = new Memo("1r-job:" + fp + ":job_old");
        Path target = dir.resolve("out.png");
        service.makeImage("1r:" + model, "a cat", "16:9", "2K", List.of(), target, m -> {}, memo);
        assertEquals(0, submits.get(), "không được gửi job mới");
        assertEquals("job_old", polled.get());
        assertEquals("PNGDATA", Files.readString(target));
        assertNull(memo.get(), "xong thì quên job");
    }

    @Test
    void changedPromptSubmitsNewJob() throws Exception {
        String model = "openai/gpt-image-2";
        String fp = ImageJobMemo.fingerprint(model, "a cat", OneRouteService.openAiSize("16:9", "2K"), List.of());
        Memo memo = new Memo("1r-job:" + fp + ":job_old");
        Path target = dir.resolve("out2.png");
        service.makeImage("1r:" + model, "a dog", "16:9", "2K", List.of(), target, m -> {}, memo);
        assertEquals(1, submits.get());
        assertEquals("job_new", polled.get());
        assertTrue(Files.exists(target));
    }
}
