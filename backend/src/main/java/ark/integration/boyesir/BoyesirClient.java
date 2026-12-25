package ark.integration.boyesir;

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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import ark.integration.byteplus.Json;

/**
 * Client HTTP cho API video của boyesir.com (https://boyesir.com/docs), xác thực "Authorization: Bearer sk-…":
 * <pre>
 * POST /v1/videos/generations   {model, prompt, duration, ratio, resolution, images[], videos[], audios[], generate_audio,
 *                                first_frame_url, last_frame_url} → {task_id, status:"queued"}
 * GET  /v1/tasks/{task_id}      → {status: queued|processing|succeeded|failed, result:{videos:[url]}, error}
 * POST /api/ai/upload           multipart "files" (≤50MB, giữ 12 giờ) → {files:[{url, name, kind, mime}]}
 * GET  /api/model-pricing       (không cần key) → {currency:"CNY", models:[{model, kind, rates|price|prices, default_duration, max_duration}]}
 * GET  /v1/dashboard/billing/subscription  (kiểu New API) → hạn mức key
 * </pre>
 * Ảnh / video / âm thanh tham chiếu phải là link http(s) công khai – file trên máy thì tải lên /api/ai/upload trước.
 * Không log API key.
 */
public final class BoyesirClient {
    public static final String DEFAULT_BASE_URL = "https://boyesir.com";

    private final HttpClient http;
    private final String baseUrl;
    private final String key;

    public BoyesirClient(String baseUrl, String key) {
        this.baseUrl = normalize(baseUrl);
        this.key = key;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NEVER) // tự theo redirect để không gửi key sang máy chủ khác
                .build();
    }

    static String normalize(String baseUrl) {
        return (baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl.trim()).replaceAll("/+$", "").replaceAll("/v1$", "");
    }

    /** Tạo task video (không tự gửi lại – tránh trừ tiền 2 lần). */
    public Map<String, Object> create(Map<String, Object> body) throws IOException, InterruptedException {
        HttpRequest req = auth(HttpRequest.newBuilder(URI.create(baseUrl + "/v1/videos/generations")))
                .timeout(Duration.ofMinutes(3))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8))
                .build();
        return handle(http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    /** Mã task trong phản hồi tạo: task_id (dự phòng id / data.task_id). */
    public static String taskId(Map<String, Object> created) {
        for (Object[] p : new Object[][] {{"task_id"}, {"id"}, {"data", "task_id"}, {"data", "id"}}) {
            String id = Json.str(created, p);
            if (id != null && !id.isBlank()) return id;
        }
        return null;
    }

    public Map<String, Object> task(String id) throws IOException, InterruptedException {
        return get("/v1/tasks/" + enc(id), Duration.ofSeconds(60), true);
    }

    /** Link video trong task đã xong: result.videos[0] (dự phòng result.video_url / url / video_url). */
    public static String videoUrl(Object task) {
        List<?> v = Json.list(task, "result", "videos");
        if (!v.isEmpty() && v.get(0) != null) {
            Object first = v.get(0);
            String u = first instanceof Map ? Json.str(first, "url") : String.valueOf(first);
            if (u != null && !u.isBlank()) return absolute(u);
        }
        for (Object[] p : new Object[][] {{"result", "video_url"}, {"result", "url"}, {"video_url"}, {"url"}}) {
            String u = Json.str(task, p);
            if (u != null && !u.isBlank()) return absolute(u);
        }
        return null;
    }

    static String absolute(String u) {
        return u.startsWith("/") ? DEFAULT_BASE_URL + u : u;
    }

    /** Lý do lỗi của task thất bại. */
    public static String taskError(Object task) {
        Object err = Json.path(task, "error");
        String msg = err instanceof Map ? Json.str(err, "message") : err instanceof String s && !s.isBlank() ? s : null;
        if (msg == null) msg = Json.str(task, "message");
        if (msg == null) msg = Json.str(task, "fail_reason");
        return msg == null ? "task thất bại (không rõ lý do)" : msg;
    }

    /** Bảng giá + danh sách model (không cần key). */
    public Map<String, Object> pricing() throws IOException, InterruptedException {
        return get("/api/model-pricing", Duration.ofSeconds(30), false);
    }

    /** Hạn mức key (endpoint kiểu New API, có thể không có). */
    public Map<String, Object> subscription() throws IOException, InterruptedException {
        return get("/v1/dashboard/billing/subscription", Duration.ofSeconds(30), true);
    }

    /** Tải một file lên kho tạm của boyesir (giữ 12 giờ) → link công khai. */
    public String upload(Path file) throws IOException, InterruptedException {
        if (!Files.isRegularFile(file)) throw new IllegalArgumentException(file.getFileName() + " không còn trên máy");
        if (Files.size(file) > 50L * 1024 * 1024) throw new IllegalArgumentException(file.getFileName() + " > 50 MB – boyesir không nhận");
        String boundary = "----ark" + UUID.randomUUID().toString().replace("-", "");
        String name = file.getFileName().toString().replaceAll("[\"\\r\\n]", "_");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"files\"; filename=\"" + name + "\"\r\n"
                + "Content-Type: " + mime(name) + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.writeBytes(Files.readAllBytes(file));
        out.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest req = auth(HttpRequest.newBuilder(URI.create(baseUrl + "/api/ai/upload")))
                .timeout(Duration.ofMinutes(5))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
                .build();
        Map<String, Object> r = handle(http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
        String url = Json.str(r, "files", 0, "url");
        if (url == null || url.isBlank()) throw new IOException("boyesir không trả link file sau khi tải lên " + name);
        return absolute(url);
    }

    static String mime(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".mov")) return "video/quicktime";
        if (n.endsWith(".webm")) return "video/webm";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".wav")) return "audio/wav";
        if (n.endsWith(".m4a")) return "audio/mp4";
        return "application/octet-stream";
    }

    /** Tải video đã xong vào target (file tạm rồi đổi tên). Theo tối đa 5 redirect; sang máy chủ khác thì bỏ key. */
    public void download(String url, Path target) throws IOException, InterruptedException {
        URI uri = URI.create(absolute(url));
        URI home = URI.create(baseUrl);
        HttpResponse<InputStream> res = null;
        for (int hop = 0; hop <= 5; hop++) {
            HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(15)).GET();
            if (sameHost(uri, home)) auth(b);
            res = http.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
            int s = res.statusCode();
            if (s / 100 == 3 && res.headers().firstValue("Location").isPresent()) {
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
            throw error(res.statusCode(), text);
        }
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".part");
        try (InputStream in = res.body()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) { // đứt giữa chừng: không để file .part dở trong thư mục người dùng
            Files.deleteIfExists(tmp);
            throw e;
        }
        if (Files.size(tmp) == 0) {
            Files.deleteIfExists(tmp);
            throw new IOException("boyesir trả về file video rỗng");
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    static boolean sameHost(URI a, URI b) {
        return a.getHost() != null && a.getHost().equalsIgnoreCase(b.getHost()) && Objects.equals(a.getScheme(), b.getScheme());
    }

    // ---------- HTTP ----------

    private HttpRequest.Builder auth(HttpRequest.Builder b) {
        if (key != null && !key.isBlank()) b.header("Authorization", "Bearer " + key);
        return b;
    }

    private Map<String, Object> get(String path, Duration timeout, boolean withKey) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(timeout).GET();
        if (withKey) auth(b);
        return handle(http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> handle(HttpResponse<String> res) throws BoyesirException {
        if (res.statusCode() / 100 != 2) throw error(res.statusCode(), res.body());
        try {
            Object v = Json.parse(res.body() == null || res.body().isBlank() ? "{}" : res.body());
            return v instanceof Map ? (Map<String, Object>) v : Map.of("data", v);
        } catch (IllegalArgumentException e) {
            throw new BoyesirException(res.statusCode(), "Phản hồi boyesir không phải JSON: " + cut(res.body()));
        }
    }

    /** Lỗi có nhiều dạng: {"detail": "..."}, {"error": {"message"}}, {"message"}, {"error": "..."}. */
    static BoyesirException error(int status, String body) {
        String msg = null;
        try {
            Object v = Json.parse(body == null || body.isBlank() ? "{}" : body);
            Object err = Json.path(v, "error");
            if (err instanceof Map) msg = Json.str(err, "message");
            else if (err instanceof String s && !s.isBlank()) msg = s;
            for (String k : new String[] {"detail", "message", "msg"}) {
                if (msg != null && !msg.isBlank()) break;
                Object m = Json.path(v, k);
                if (m instanceof String s && !s.isBlank()) msg = s;
                else if (m != null && !(m instanceof Map)) msg = String.valueOf(m);
            }
        } catch (IllegalArgumentException | ClassCastException ignored) {
            msg = cut(body);
        }
        if (msg == null || msg.isBlank() || msg.startsWith("<")) msg = defaultMessage(status);
        return new BoyesirException(status, msg);
    }

    static String defaultMessage(int status) {
        return switch (status) {
            case 400, 422 -> "Tham số không hợp lệ (model, thời lượng, tỉ lệ, độ phân giải hoặc link ảnh)";
            case 401 -> "API key boyesir sai hoặc đã bị xoá";
            case 402 -> "Không đủ số dư boyesir";
            case 403 -> "Key không có quyền";
            case 404 -> "Không tìm thấy task (boyesir chỉ giữ task 2 giờ)";
            case 413 -> "File quá 50 MB";
            case 429 -> "Gửi quá nhanh";
            case 502 -> "Dịch vụ tạo video của boyesir lỗi (đã hoàn tiền)";
            case 504 -> "boyesir tạo video quá giờ (đã hoàn tiền)";
            default -> "Lỗi HTTP " + status;
        };
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String cut(String s) {
        if (s == null) return "";
        s = s.strip();
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
