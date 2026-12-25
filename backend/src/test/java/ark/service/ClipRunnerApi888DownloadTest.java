package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ark.integration.api888.Api888Client;
import ark.integration.api888.Api888Exception;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tải video 888API sau khi task xong: link hỏng → endpoint /content; vẫn lỗi → IOException thường (giữ taskId, không gửi task mới). */
class ClipRunnerApi888DownloadTest {
    private HttpServer server;
    private Api888Client client;
    private final AtomicBoolean contentDown = new AtomicBoolean(false);

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/videos/", ex -> {
            if (contentDown.get()) send(ex, 404, "{\"error\":{\"message\":\"gone\"}}");
            else send(ex, 200, "MP4DATA");
        });
        server.start();
        client = new Api888Client("http://127.0.0.1:" + server.getAddress().getPort(), "sk-test");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void relativeLinkDownloads(@TempDir Path dir) throws Exception {
        Path out = dir.resolve("a.mp4");
        ClipRunnerApi888.downloadDone(client, "task_1", "/v1/videos/task_1/content", out);
        assertEquals("MP4DATA", Files.readString(out));
    }

    @Test
    void garbageLinkFallsBackToContentEndpoint(@TempDir Path dir) throws Exception {
        Path out = dir.resolve("b.mp4");
        ClipRunnerApi888.downloadDone(client, "task_1", "ht tp://rác", out);
        assertEquals("MP4DATA", Files.readString(out));
    }

    @Test
    void stillFailingIsPlainIoException(@TempDir Path dir) {
        contentDown.set(true);
        IOException e = assertThrows(IOException.class,
                () -> ClipRunnerApi888.downloadDone(client, "task_9", "/v1/videos/task_9/content", dir.resolve("c.mp4")));
        assertFalse(e instanceof Api888Exception); // ClipErrorPolicy → lỗi tạm thời, giữ taskId
        assertTrue(e.getMessage().contains("task_9"));
    }

    private static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }
}
