package ark.service;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Máy chủ App Manager giả trên 127.0.0.1: ký giấy phép bằng khóa tự tạo. Test không bao giờ gọi máy chủ thật. */
public final class FakeLicenseServer implements AutoCloseable {
    public static final long DAY = 86_400_000L;
    private static final ObjectMapper JSON = new ObjectMapper();
    private final KeyPair keys;
    private final HttpServer http;
    /** null = cho phép; không thì trả nguyên mã HTTP + nội dung này cho /check và /login. */
    public record Answer(int status, String body) {}
    public volatile Answer answer;
    public volatile long leaseMs = 3 * DAY;
    public volatile boolean badSignature;
    public volatile Runnable onLogout = () -> {};
    public final AtomicInteger checks = new AtomicInteger();

    public FakeLicenseServer(int port) throws Exception {
        keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        http = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
        http.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "fake-license");
            t.setDaemon(true);
            return t;
        }));
        http.createContext("/api/client/", this::handle);
        http.start();
    }

    public String url() {
        return "http://127.0.0.1:" + http.getAddress().getPort();
    }

    public String publicKey() {
        return Base64.getEncoder().encodeToString(keys.getPublic().getEncoded());
    }

    /** Quản trị viên khóa tài khoản / gỡ máy… */
    public void deny(int status, String code, String error) {
        answer = new Answer(status, "{\"ok\":false,\"code\":\"" + code + "\",\"error\":\"" + error + "\"}");
    }

    public void allow() {
        answer = null;
    }

    private void handle(HttpExchange x) throws IOException {
        try (x) {
            JsonNode in = JSON.readTree(x.getRequestBody().readAllBytes());
            String path = x.getRequestURI().getPath();
            if (path.endsWith("/check")) checks.incrementAndGet();
            Answer a = answer;
            if (path.endsWith("/logout")) onLogout.run();
            if (path.endsWith("/logout")) a = new Answer(200, "{\"ok\":true}");
            if (a == null) a = new Answer(200, "{\"ok\":true,\"token\":\"khoa-gia\",\"lease\":" + lease(in.path("machineId").asText(), in.path("app").asText()) + "}");
            byte[] b = a.body().getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(a.status(), b.length);
            x.getResponseBody().write(b);
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private String lease(String machine, String app) throws Exception {
        long now = System.currentTimeMillis();
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(JSON.writeValueAsBytes(JSON.createObjectNode()
                .put("user", "thu-nghiem").put("name", "Người thử").put("role", "user").put("app", app).put("mid", machine)
                .put("iat", now).put("exp", now + leaseMs)));
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(keys.getPrivate());
        s.update((badSignature ? "x" + payload : payload).getBytes(StandardCharsets.US_ASCII));
        return "{\"payload\":\"" + payload + "\",\"sig\":\"" + Base64.getEncoder().encodeToString(s.sign()) + "\"}";
    }

    @Override
    public void close() {
        http.stop(0);
    }
}
