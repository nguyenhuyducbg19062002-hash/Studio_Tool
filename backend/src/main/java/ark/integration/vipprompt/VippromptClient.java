package ark.integration.vipprompt;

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
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;

import ark.integration.byteplus.Json;

/**
 * Client Vipprompt / 狼帧 (tài liệu https://vipprompt.cn/api-docs/unified, đọc 28/12/2026). Xác thực "Authorization: Bearer KEY".
 *
 * <p>Video: POST /v1/videos (kèm X-LF-Task-ID do app tạo) → 202 {id, status: accepted}; GET /v1/videos/tasks/{id}
 * (accepted / queued / running / succeeded / failed; xong có video_url / download_url, giữ 24 giờ).
 * <p>Ảnh: POST /v1/images/generations hoặc /v1/images/edits (JSON, image = mảng link) với "Prefer: respond-async";
 * GET /v1/images/tasks/{id} (thành công là status "success", ảnh ở data[].url).
 * <p>Ảnh / video trên máy: POST /v1/reference-media gửi thẳng byte (octet-stream + X-Media-Kind + X-File-Name + X-Content-SHA256),
 * trả {url} (có thể là đường dẫn tương đối), giữ 24 giờ; mỗi tài khoản tối đa 2 lượt tải lên cùng lúc.
 * <p>Danh mục model + giá: GET /api/relay/groups (công khai, không cần key). Không gửi key sang máy chủ khác khi theo redirect.
 */
public final class VippromptClient {
    public static final String BASE = "https://vipprompt.cn";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final String baseUrl;
    private final String key;

    public VippromptClient(String baseUrl, String key) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.key = key;
    }

    public String baseUrl() {
        return baseUrl;
    }

    // ---------- video ----------

    public Map<String, Object> createVideo(Map<String, Object> body, String taskId) throws IOException, InterruptedException {
        return send("POST", "/v1/videos", body, Map.of("X-LF-Task-ID", taskId), Duration.ofMinutes(3));
    }

    public Map<String, Object> video(String id) throws IOException, InterruptedException {
        return send("GET", "/v1/videos/tasks/" + enc(id), null, Map.of("X-LF-Task-ID", id), Duration.ofSeconds(30));
    }

    // ---------- ảnh ----------

    public Map<String, Object> createImage(boolean edits, Map<String, Object> body, String taskId) throws IOException, InterruptedException {
        return send("POST", edits ? "/v1/images/edits" : "/v1/images/generations", body,
                Map.of("X-LF-Task-ID", taskId, "Prefer", "respond-async"), Duration.ofMinutes(3));
    }

    public Map<String, Object> image(String id) throws IOException, InterruptedException {
        return send("GET", "/v1/images/tasks/" + enc(id), null, null, Duration.ofSeconds(30));
    }

    // ---------- khác ----------

    public Map<String, Object> models() throws IOException, InterruptedException {
        return send("GET", "/v1/models", null, null, Duration.ofSeconds(30));
    }

    /** Danh mục model đầy đủ (năng lực + giá) – công khai, không gửi key. */
    public Map<String, Object> catalog() throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/api/relay/groups")).timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json").GET().build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (r.statusCode() / 100 != 2) throw error(r.statusCode(), r.body(), null);
        return asMap(Json.parse(r.body()));
    }

    /**
     * Tải một file trên máy lên Vipprompt làm ảnh / video tham chiếu. kind = image | video | audio. Trả link tuyệt đối
     * (đường dẫn tương đối "/g/…" được ghép với địa chỉ trang).
     */
    public String uploadReference(Path file, String kind) throws IOException, InterruptedException {
        byte[] data = Files.readAllBytes(file);
        String sha;
        try {
            sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/reference-media")).timeout(Duration.ofMinutes(5))
                .header("Authorization", "Bearer " + key).header("Accept", "application/json")
                .header("Content-Type", "application/octet-stream")
                .header("X-Media-Kind", kind)
                .header("X-File-Name", enc(file.getFileName().toString()).replace("+", "%20"))
                .header("X-Content-SHA256", sha)
                .POST(HttpRequest.BodyPublishers.ofByteArray(data)).build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (r.statusCode() / 100 != 2) throw error(r.statusCode(), r.body(), r.headers().firstValue("Retry-After").orElse(null));
        Map<String, Object> m = asMap(Json.parse(r.body()));
        String url = Json.str(m, "url");
        if (url == null || url.isBlank()) throw new IOException("Vipprompt nhận file nhưng không trả link: " + r.body());
        return absolute(url);
    }

    /** Link tương đối của Vipprompt ("/g/…", "/v/…") → link đầy đủ. */
    public String absolute(String url) {
        if (url == null) return null;
        if (url.startsWith("http://") || url.startsWith("https://")) return url;
        return baseUrl + (url.startsWith("/") ? "" : "/") + url;
    }

    // ---------- HTTP ----------

    private Map<String, Object> send(String method, String path, Object body, Map<String, String> headers, Duration timeout)
            throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(timeout)
                .header("Authorization", "Bearer " + key).header("Accept", "application/json");
        if (headers != null) headers.forEach(b::header);
        if (body != null) b.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(Json.write(body)));
        else b.method(method, HttpRequest.BodyPublishers.noBody());
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (r.statusCode() / 100 != 2) throw error(r.statusCode(), r.body(), r.headers().firstValue("Retry-After").orElse(null));
        return r.body() == null || r.body().isBlank() ? Map.of() : asMap(Json.parseAnswer("Vipprompt", r.body()));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of("data", o);
    }

    /** Tải file kết quả: link của vipprompt.cn (tự theo 302 sang link tạm, không kèm key sang máy chủ khác). */
    public void download(String url, Path target) throws IOException, InterruptedException {
        URI uri = URI.create(absolute(url));
        URI home = URI.create(baseUrl);
        HttpResponse<InputStream> res = null;
        for (int hop = 0; hop <= 5; hop++) {
            HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(15)).GET();
            if (uri.getHost() != null && sameSite(uri.getHost(), home.getHost())) b.header("Authorization", "Bearer " + key);
            res = http.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
            if (res.statusCode() / 100 == 3 && res.headers().firstValue("Location").isPresent()) {
                res.body().close();
                uri = uri.resolve(res.headers().firstValue("Location").get());
                continue;
            }
            break;
        }
        if (res.statusCode() / 100 != 2) {
            String text;
            try (InputStream in = res.body()) {
                text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            throw error(res.statusCode(), text, null);
        }
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".part");
        try (InputStream in = res.body()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
        if (Files.size(tmp) == 0) {
            Files.deleteIfExists(tmp);
            throw new IOException("Vipprompt trả file rỗng: " + url);
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /** vipprompt.cn và www.vipprompt.cn là cùng một trang. */
    static boolean sameSite(String a, String b) {
        String x = a.toLowerCase(java.util.Locale.ROOT).replaceFirst("^www\\.", "");
        String y = b.toLowerCase(java.util.Locale.ROOT).replaceFirst("^www\\.", "");
        return x.equals(y);
    }

    /** {error:{message,type}} hoặc {error:"…"} hoặc {message}. */
    static VippromptException error(int status, String text, String retryAfter) {
        String msg = null;
        try {
            Object o = Json.parse(text);
            Object e = Json.path(o, "error");
            if (e instanceof Map) msg = Json.str(e, "message");
            else if (e instanceof String s) msg = s;
            if (msg == null) msg = Json.str(o, "message");
        } catch (Exception ignored) {
            // không phải JSON
        }
        if (msg == null || msg.isBlank()) msg = text == null || text.isBlank() ? "HTTP " + status : text.length() > 300 ? text.substring(0, 300) : text;
        String hint = switch (status) {
            case 401 -> " (key Vipprompt sai, đã tắt hoặc đã xoá)";
            case 402 -> " (tài khoản Vipprompt hết 积分 – nạp thêm ở vipprompt.cn/recharge)";
            case 403 -> " (key không được dùng model / nhóm này, hoặc hết dung lượng lưu file)";
            default -> "";
        };
        Integer ra = null;
        try {
            if (retryAfter != null) ra = Integer.parseInt(retryAfter.trim());
        } catch (NumberFormatException ignored) {
            // dạng ngày giờ
        }
        return new VippromptException(status, msg + hint, ra);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
