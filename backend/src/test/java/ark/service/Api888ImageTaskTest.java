package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ark.integration.api888.Api888Client;
import ark.integration.api888.Api888Exception;

/** Task ảnh bất đồng bộ 888API (/v1/images/tasks) với server giả trên máy. */
class Api888ImageTaskTest {
    private HttpServer server;
    private Api888Client client;
    private final AtomicInteger polls = new AtomicInteger();
    private final AtomicReference<String> idemKey = new AtomicReference<>();
    private final AtomicReference<String> contentType = new AtomicReference<>();
    private volatile String finalStatus = "success";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String host = "http://127.0.0.1:";
        server.createContext("/v1/images/tasks", ex -> {
            String p = ex.getRequestURI().getPath();
            if ("POST".equals(ex.getRequestMethod())) {
                idemKey.set(ex.getRequestHeaders().getFirst("Idempotency-Key"));
                contentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
                ex.getRequestBody().readAllBytes();
                send(ex, 202, "{\"id\":\"abc123\",\"status\":\"queued\",\"request_id\":\"\",\"http_status\":0}");
            } else if (p.endsWith("/result")) {
                if ("failed".equals(finalStatus)) send(ex, 400, "{\"error\":{\"message\":\"prompt blocked\",\"code\":\"sensitive_content\"}}");
                else send(ex, 200, "{\"data\":[{\"url\":\"" + host + server.getAddress().getPort() + "/img/a.png\"}]}");
            } else {
                int n = polls.incrementAndGet();
                send(ex, 200, "{\"id\":\"abc123\",\"status\":\"" + (n < 2 ? "queued" : n < 3 ? "running" : finalStatus) + "\"}");
            }
        });
        server.createContext("/img/", ex -> send(ex, 200, "PNGDATA"));
        server.start();
        client = new Api888Client("http://127.0.0.1:" + server.getAddress().getPort(), "sk-test");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void submitEditTaskThenPollAndSave(@TempDir Path dir) throws Exception {
        Path ref = Files.writeString(dir.resolve("ref.png"), "REF");
        Map<String, Object> receipt = client.submitImageEditTask("key-12345678", "gpt-image-2", "p", "1024x1024", List.of(ref));
        assertEquals("abc123", Api888Client.taskId(receipt));
        assertEquals("key-12345678", idemKey.get());
        assertTrue(contentType.get().startsWith("multipart/form-data; boundary="));
        Map<String, Object> res = Api888ImageTasks.waitTask(client, "abc123", "t", m -> {}, 10, 0);
        Path out = dir.resolve("out.png");
        client.saveImage(res, out);
        assertEquals("PNGDATA", Files.readString(out));
        assertEquals(3, polls.get());
    }

    @Test
    void failedTaskThrowsOriginalError() {
        finalStatus = "failed";
        Api888Exception e = assertThrows(Api888Exception.class, () -> Api888ImageTasks.waitTask(client, "abc123", "t", m -> {}, 10, 0));
        assertEquals(400, e.status());
        assertTrue(e.getMessage().contains("prompt blocked"));
    }

    @Test
    void expiredTaskIsMarkedForResubmit() {
        finalStatus = "expired";
        Api888Exception e = assertThrows(Api888Exception.class, () -> Api888ImageTasks.waitTask(client, "abc123", "t", m -> {}, 10, 0));
        assertEquals(Api888Service.TASK_EXPIRED, e.code());
    }

    @Test
    void nginxHtml429IsReadable() throws Exception {
        server.createContext("/v1/images/tasks/generations", ex -> {
            ex.getRequestBody().readAllBytes();
            send(ex, 429, "<html>\r\n<head><title>429 Too Many Requests</title></head>\r\n<body></body></html>");
        });
        Api888Exception e = assertThrows(Api888Exception.class, () -> client.submitImageTask("key-12345678", Map.of("model", "m")));
        assertEquals(429, e.status());
        assertTrue(e.getMessage().contains("429 Too Many Requests") && !e.getMessage().contains("<html>"), e.getMessage());
    }

    private static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, b.length == 0 ? -1 : b.length);
        if (b.length > 0) ex.getResponseBody().write(b);
        ex.close();
    }
}
