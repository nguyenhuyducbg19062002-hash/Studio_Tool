package ark.integration.api888;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ark.integration.byteplus.Json;
import ark.service.Api888Service;

/** Tạo ảnh 888API (/v1/images/generations, /v1/images/edits) với server giả trên máy. */
class Api888ImageTest {
    private HttpServer server;
    private Api888Client client;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastType = new AtomicReference<>();
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 1, 2, 3};

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String base = "http://127.0.0.1:%d";
        server.createContext("/v1/images/generations", ex -> {
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            lastType.set(ex.getRequestHeaders().getFirst("Content-Type"));
            send(ex, 200, "{\"created\":1,\"data\":[{\"b64_json\":\"" + Base64.getEncoder().encodeToString(PNG) + "\"}]}");
        });
        server.createContext("/v1/images/edits", ex -> {
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
            lastType.set(ex.getRequestHeaders().getFirst("Content-Type"));
            send(ex, 200, "{\"data\":[{\"url\":\"" + String.format(base, server.getAddress().getPort()) + "/img/out.png\"}]}");
        });
        server.createContext("/img/", ex -> {
            ex.sendResponseHeaders(200, PNG.length);
            ex.getResponseBody().write(PNG);
            ex.close();
        });
        server.start();
        client = new Api888Client("http://127.0.0.1:" + server.getAddress().getPort(), "sk-test");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void textToImageSavesBase64(@TempDir Path dir) throws Exception {
        Map<String, Object> r = client.generateImage(Map.of("model", "gpt-image-2", "prompt", "một người", "n", 1, "size", "2048x1152"));
        assertTrue(lastType.get().startsWith("application/json"));
        assertTrue(lastBody.get().contains("\"model\":\"gpt-image-2\""));
        Path out = dir.resolve("a/x.png");
        client.saveImage(r, out);
        assertArrayEquals(PNG, Files.readAllBytes(out));
    }

    @Test
    void editSendsFilesAsRepeatedImageFieldAndDownloadsUrl(@TempDir Path dir) throws Exception {
        Path a = dir.resolve("CHAR-A-1.png");
        Path b = dir.resolve("face.jpg");
        Files.write(a, PNG);
        Files.write(b, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1});
        Map<String, Object> r = client.editImage("gpt-image-2", "same person", "2048x1152", List.of(a, b));
        assertTrue(lastType.get().startsWith("multipart/form-data; boundary="));
        String body = lastBody.get();
        assertTrue(body.contains("name=\"image[]\"; filename=\"CHAR-A-1.png\""));
        assertTrue(body.contains("name=\"image[]\"; filename=\"face.jpg\"\r\nContent-Type: image/jpeg"));
        assertTrue(body.contains("name=\"size\"\r\n\r\n2048x1152"));
        assertTrue(body.contains("name=\"response_format\"\r\n\r\nurl"));
        Path out = dir.resolve("out.png");
        client.saveImage(r, out);
        assertArrayEquals(PNG, Files.readAllBytes(out));
        assertEquals(1, Json.list(r, "data").size());
    }

    @Test
    void singleReferenceUsesPlainImageField(@TempDir Path dir) throws Exception {
        Path a = dir.resolve("a.png");
        Files.write(a, PNG);
        client.editImage("gpt-image-2", "p", null, List.of(a));
        assertTrue(lastBody.get().contains("name=\"image\"; filename=\"a.png\""));
        assertTrue(!lastBody.get().contains("name=\"size\""));
    }

    @Test
    void imageModelsAreMarked() {
        assertTrue(Api888Service.IMAGE_MODELS.stream().allMatch(m -> Api888Service.isImageModel(m.id())));
        assertTrue(Api888Service.IMAGE_MODELS.stream().anyMatch(m -> m.id().equals("888:gpt-image-2")));
        assertTrue(!Api888Service.isImageModel("seedream-5-0-260128"));
        assertNull(null);
    }

    private static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }
}
