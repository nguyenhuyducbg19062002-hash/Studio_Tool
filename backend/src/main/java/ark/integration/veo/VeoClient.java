package ark.integration.veo;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import ark.integration.byteplus.Json;

/**
 * Client HTTP cho engine Veo (mã Vidora Studio chạy bằng Node trên 127.0.0.1:&lt;cổng&gt;):
 * <pre>
 * GET  /api/health                                   → engine đang chạy
 * GET  /api/accounts                                 → {tên: {type: pro|ultra, status…}} (có cookie – chỉ đọc tên / loại / trạng thái)
 * POST /api/generation-jobs {endpoint, data, accounts} → 202 {jobId}
 * GET  /api/generation-jobs/{id}                     → {status: queued|running|done, result?}
 * GET  /video-proxy?url&amp;a                            → file mp4 (engine tự gắn cookie của tài khoản)
 * </pre>
 * Engine tự chọn tài khoản rảnh, tự tải ảnh tham chiếu lên đúng tài khoản, tự đổi tài khoản khi một tài khoản lỗi.
 */
public final class VeoClient {
    private final HttpClient http;
    private final String baseUrl;

    public VeoClient(int port) {
        this.baseUrl = "http://127.0.0.1:" + port;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).version(HttpClient.Version.HTTP_1_1).build();
    }

    public String baseUrl() {
        return baseUrl;
    }

    public boolean alive() {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/health")).timeout(Duration.ofSeconds(4)).GET().build();
            return http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode() / 100 == 2;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Tài khoản Google trong engine: chỉ tên, loại (pro / ultra), trạng thái. Không trả cookie ra ngoài. */
    public List<Map<String, Object>> accounts() throws IOException, InterruptedException {
        Object all = getJson("/api/accounts", Duration.ofSeconds(20));
        List<Map<String, Object>> out = new ArrayList<>();
        if (!(all instanceof Map<?, ?> m)) return out;
        for (Map.Entry<?, ?> e : m.entrySet()) {
            Object v = e.getValue();
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("name", String.valueOf(e.getKey()));
            a.put("type", Json.str(v, "type") == null ? "" : Json.str(v, "type").toLowerCase(Locale.ROOT));
            a.put("status", Json.str(v, "status") == null ? "" : Json.str(v, "status"));
            out.add(a);
        }
        return out;
    }

    /** Gửi một video; trả về jobId của engine. */
    public String submit(Map<String, Object> data, List<String> accounts) throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("endpoint", "/generate-video");
        body.put("data", data);
        body.put("accounts", accounts);
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/generation-jobs"))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Object json = parse(res.body());
        if (res.statusCode() / 100 != 2 || !Boolean.TRUE.equals(Json.path(json, "success"))) {
            throw new VeoException(res.statusCode(), Json.str(json, "errorCode"), message(json, res.body()), false, false);
        }
        String id = Json.str(json, "jobId");
        if (id == null) throw new IOException("Engine Veo không trả về jobId");
        return id;
    }

    /** Trạng thái job. 404 = engine không còn job (vừa khởi động lại / job quá 30 phút). */
    public Map<String, Object> job(String jobId) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/generation-jobs/" + enc(jobId)))
                .timeout(Duration.ofSeconds(30)).GET().build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Object json = parse(res.body());
        if (res.statusCode() == 404) throw new VeoException(404, "JOB_MISSING", "Engine Veo không còn job " + jobId, true, false);
        if (res.statusCode() / 100 != 2) throw new IOException("Engine Veo HTTP " + res.statusCode() + ": " + message(json, res.body()));
        @SuppressWarnings("unchecked")
        Map<String, Object> m = json instanceof Map ? (Map<String, Object>) json : Map.of();
        return m;
    }

    /** Tải video qua engine (engine gắn cookie của đúng tài khoản đã tạo video). */
    public void download(String url, String account, Path target) throws IOException, InterruptedException {
        String q = "/video-proxy?url=" + enc(url) + "&a=" + enc(account == null ? "" : account);
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + q)).timeout(Duration.ofMinutes(10)).GET().build();
        HttpResponse<InputStream> res = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (res.statusCode() / 100 != 2) {
            String text;
            try (InputStream in = res.body()) {
                text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            throw new IOException("Không tải được video Veo (HTTP " + res.statusCode() + "): " + text);
        }
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".part");
        try (InputStream in = res.body()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        }
        if (Files.size(tmp) < 1024) {
            Files.deleteIfExists(tmp);
            throw new IOException("Engine Veo trả về file video rỗng");
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Kết quả lỗi của job đã xong → VeoException (giữ mã lỗi Google và giải thích tiếng Việt của engine). */
    public static VeoException failure(Object result) {
        String code = Json.str(result, "errorCode");
        if (code == null && Json.path(result, "errorCode") != null) code = String.valueOf(Json.path(result, "errorCode"));
        String msg = Json.str(result, "error");
        String title = Json.str(result, "explanation", "title");
        String hint = Json.str(result, "explanation", "hint");
        if (msg == null) msg = "Veo tạo video thất bại";
        if (title != null && !msg.contains(title)) msg = title + ": " + msg;
        if (hint != null && !hint.isBlank() && !msg.contains(hint)) msg += " – " + hint;
        boolean auth = Boolean.TRUE.equals(Json.path(result, "isAuthError"));
        String c = code == null ? "" : code.toUpperCase(Locale.ROOT);
        boolean account = auth || "account".equals(Json.str(result, "explanation", "category"))
                || c.contains("ALL_ACCOUNTS_UNAVAILABLE") || c.equals("900");
        return new VeoException(0, code, msg, Boolean.TRUE.equals(Json.path(result, "retryable")), account);
    }

    // ---------- HTTP ----------

    private Object getJson(String path, Duration timeout) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(timeout).GET().build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Object json = parse(res.body());
        if (res.statusCode() / 100 != 2) throw new IOException("Engine Veo HTTP " + res.statusCode() + ": " + message(json, res.body()));
        return json;
    }

    private static Object parse(String body) {
        try {
            return body == null || body.isBlank() ? Map.of() : Json.parse(body);
        } catch (RuntimeException e) {
            return Map.of();
        }
    }

    private static String message(Object json, String raw) {
        String m = Json.str(json, "error");
        if (m != null) return m;
        return raw == null ? "" : raw.length() > 300 ? raw.substring(0, 300) : raw;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
