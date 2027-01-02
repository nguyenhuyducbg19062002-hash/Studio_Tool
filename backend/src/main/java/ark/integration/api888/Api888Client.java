package ark.integration.api888;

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
import java.util.Map;
import java.util.Objects;

import ark.integration.byteplus.Json;

/**
 * Client HTTP cho API video của 888API (https://888api.xin/docs), xác thực "Authorization: Bearer sk-…":
 * <pre>
 * POST /v1/videos                {model, prompt, duration, seconds, ratio, resolution, images:[url…]} → {id, status:"queued"}
 * GET  /v1/videos/{id}           → {id, status: queued|in_progress|completed|failed, progress, url, error|message}
 * GET  /v1/videos/{id}/content   → file mp4 (có thể 302 sang nơi khác – chỉ gửi kèm key khi cùng máy chủ)
 * GET  /v1/wallet/balance        → {success, data:{currency, available_balance…}}
 * GET  /v1/models                → {data:[{id}…]}
 * </pre>
 * Ảnh tham chiếu phải là link HTTPS công khai (không nhận base64). Không log API key.
 */
public final class Api888Client {
    public static final String DEFAULT_BASE_URL = "https://888api.xin";

    private final HttpClient http;
    private final String baseUrl;
    private final String key;

    public Api888Client(String baseUrl, String key) {
        this.baseUrl = (baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl.trim()).replaceAll("/+$", "").replaceAll("/v1$", "");
        this.key = Objects.requireNonNull(key, "key");
        this.http = HttpClient.newBuilder()
                // HTTP/1.1: mỗi yêu cầu một kết nối riêng. Mặc định HTTP/2 dồn mọi ảnh vào MỘT kết nối; 888API gửi GOAWAY (hoặc mạng / VPN
                // đổi đường) là mọi ảnh đang chạy hỏng cùng lúc (18/12/2026: 99 ảnh "GOAWAY received" trong 4 phút).
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NEVER) // tự theo redirect để không gửi key sang máy chủ khác
                .build();
    }

    /** Tạo task (không tự gửi lại). Model có bước tải ảnh về máy chủ 888API có thể mất tới 5 phút mới trả lời. */
    public Map<String, Object> create(Map<String, Object> body) throws IOException, InterruptedException {
        HttpRequest req = auth(HttpRequest.newBuilder(URI.create(baseUrl + "/v1/videos")))
                .timeout(Duration.ofMinutes(6))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8))
                .build();
        return handle(http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    /**
     * Tạo ảnh từ chữ (đồng bộ): POST /v1/images/generations {model, prompt, n, size, response_format:"url"} → {data:[{url}|{b64_json}]}.
     * Tài liệu: ảnh 4K có thể mất lâu (chờ tối đa 40 phút); hết giờ / đứt kết nối không chứng minh là chưa tạo → không tự gửi lại.
     */
    public Map<String, Object> generateImage(Map<String, Object> body) throws IOException, InterruptedException {
        HttpRequest req = auth(HttpRequest.newBuilder(URI.create(baseUrl + "/v1/images/generations")))
                .timeout(Duration.ofMinutes(40))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8))
                .build();
        return handle(http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    /**
     * Tạo ảnh theo ảnh tham chiếu (đồng bộ): POST /v1/images/edits multipart – model, prompt, size, n, response_format và file
     * ảnh trên máy (1 ảnh: trường "image", nhiều ảnh: lặp "image[]"). Không cần link công khai.
     */
    public Map<String, Object> editImage(String model, String prompt, String size, java.util.List<Path> images)
            throws IOException, InterruptedException {
        Multipart m = multipart(model, prompt, size, images);
        HttpRequest req = auth(HttpRequest.newBuilder(URI.create(baseUrl + "/v1/images/edits")))
                .timeout(Duration.ofMinutes(40))
                .header("Content-Type", m.contentType())
                .POST(HttpRequest.BodyPublishers.ofByteArray(m.body()))
                .build();
        return handle(http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    /** Thân multipart của /v1/images/edits và /v1/images/tasks/edits. */
    record Multipart(String contentType, byte[] body) {}

    static Multipart multipart(String model, String prompt, String size, java.util.List<Path> images) throws IOException {
        String boundary = "----ark888" + java.util.UUID.randomUUID().toString().replace("-", "");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        java.util.function.BiConsumer<String, String> field = (k, v) -> out.writeBytes(("--" + boundary
                + "\r\nContent-Disposition: form-data; name=\"" + k + "\"\r\n\r\n" + v + "\r\n").getBytes(StandardCharsets.UTF_8));
        field.accept("model", model);
        field.accept("prompt", prompt);
        if (size != null && !size.isBlank()) field.accept("size", size);
        field.accept("n", "1");
        field.accept("response_format", "url");
        String name = images.size() == 1 ? "image" : "image[]";
        for (Path p : images) {
            String file = p.getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_");
            String mime = file.toLowerCase(java.util.Locale.ROOT).endsWith(".png") ? "image/png"
                    : file.toLowerCase(java.util.Locale.ROOT).endsWith(".webp") ? "image/webp" : "image/jpeg";
            out.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\"" + file
                    + "\"\r\nContent-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.writeBytes(Files.readAllBytes(p));
            out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return new Multipart("multipart/form-data; boundary=" + boundary, out.toByteArray());
    }

    // ---------- ảnh bất đồng bộ (888api.xin/docs › 图片异步任务) ----------
    // POST /v1/images/tasks/generations (JSON) | /v1/images/tasks/edits (multipart), header Idempotency-Key → 202 {id, status}
    // GET  /v1/images/tasks/{id} → {status: queued|running|success|failed|expired|interrupted|unknown}; mỗi 5–10s
    // GET  /v1/images/tasks/{id}/result → JSON gốc (thành công: data[].url) hoặc mã lỗi + nội dung lỗi gốc; gọi sớm → 409
    // GET  /v1/images/tasks/by-key (header Idempotency-Key) → tìm lại task khi gửi xong mà mất phản hồi
    // Mỗi tài khoản: chạy cùng lúc 2 task, tính cả hàng chờ tối đa 24; chờ quá 15 phút chưa chạy → expired.

    /** Gửi task tạo ảnh từ chữ. Không tự gửi lại: mất phản hồi thì tìm bằng {@link #imageTaskByKey}. */
    public Map<String, Object> submitImageTask(String idempotencyKey, Map<String, Object> body) throws IOException, InterruptedException {
        HttpRequest req = auth(HttpRequest.newBuilder(URI.create(baseUrl + "/v1/images/tasks/generations")))
                .timeout(Duration.ofMinutes(3))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Idempotency-Key", idempotencyKey)
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8))
                .build();
        return handle(http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    /** Gửi task tạo ảnh theo ảnh tham chiếu (multipart, file trên máy). Thân tối đa 32 MiB. */
    public Map<String, Object> submitImageEditTask(String idempotencyKey, String model, String prompt, String size, java.util.List<Path> images)
            throws IOException, InterruptedException {
        Multipart m = multipart(model, prompt, size, images);
        if (m.body().length > 32L * 1024 * 1024) {
            throw new Api888Exception(413, null, "Ảnh tham chiếu quá lớn: " + (m.body().length / 1024 / 1024) + " MiB (888API nhận tối đa 32 MiB mỗi ảnh tạo)", null);
        }
        HttpRequest req = auth(HttpRequest.newBuilder(URI.create(baseUrl + "/v1/images/tasks/edits")))
                .timeout(Duration.ofMinutes(5))
                .header("Content-Type", m.contentType())
                .header("Idempotency-Key", idempotencyKey)
                .POST(HttpRequest.BodyPublishers.ofByteArray(m.body()))
                .build();
        return handle(http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    public Map<String, Object> imageTask(String id) throws IOException, InterruptedException {
        return get("/v1/images/tasks/" + enc(id), Duration.ofSeconds(60));
    }

    /** Kết quả task đã xong: thành công → JSON tạo ảnh gốc ({data:[{url}]}); thất bại → ném Api888Exception với mã lỗi gốc. */
    public Map<String, Object> imageTaskResult(String id) throws IOException, InterruptedException {
        return get("/v1/images/tasks/" + enc(id) + "/result", Duration.ofMinutes(2));
    }

    /** Tìm task theo Idempotency-Key đã gửi (404 = 888API chưa nhận task này). */
    public Map<String, Object> imageTaskByKey(String idempotencyKey) throws IOException, InterruptedException {
        HttpRequest req = auth(HttpRequest.newBuilder(URI.create(baseUrl + "/v1/images/tasks/by-key")))
                .timeout(Duration.ofSeconds(30))
                .header("Idempotency-Key", idempotencyKey)
                .GET()
                .build();
        return handle(http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    public static boolean hasImage(Map<String, Object> result) {
        return Json.str(result, "data", 0, "b64_json") != null || Json.str(result, "data", 0, "url") != null;
    }

    /**
     * Lưu ảnh đầu tiên của phản hồi tạo ảnh vào target: data[0].b64_json (giải mã) hoặc data[0].url (tải về; khác máy chủ thì
     * không kèm key). Tải lỗi được thử lại tối đa 3 lần (chỉ tải lại, không tạo lại ảnh).
     */
    public void saveImage(Map<String, Object> result, Path target) throws IOException, InterruptedException {
        Object first = Json.list(result, "data").isEmpty() ? null : Json.list(result, "data").get(0);
        String b64 = Json.str(first, "b64_json");
        String url = Json.str(first, "url");
        Files.createDirectories(target.getParent());
        if (b64 != null && !b64.isBlank()) {
            String data = b64.contains(",") && b64.startsWith("data:") ? b64.substring(b64.indexOf(',') + 1) : b64;
            Files.write(target, java.util.Base64.getMimeDecoder().decode(data));
            return;
        }
        if (url == null || url.isBlank()) throw new IOException("888API không trả ảnh (thiếu data[0].url / b64_json): " + cut(Json.write(result)));
        IOException last = null;
        for (long w : new long[] {0, 3000, 8000}) {
            if (w > 0) Thread.sleep(w);
            try {
                download(null, url, target);
                return;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }

    /** Mã task trong phản hồi tạo: id, một số phản hồi dùng task_id. */
    public static String taskId(Map<String, Object> created) {
        String id = Json.str(created, "id");
        if (id == null || id.isBlank()) id = Json.str(created, "task_id");
        if (id == null || id.isBlank()) id = Json.str(created, "data", "id");
        if (id == null || id.isBlank()) id = Json.str(created, "data", "task_id");
        return id == null || id.isBlank() ? null : id;
    }

    public Map<String, Object> task(String id) throws IOException, InterruptedException {
        return get("/v1/videos/" + enc(id), Duration.ofSeconds(60));
    }

    public Map<String, Object> balance() throws IOException, InterruptedException {
        return get("/v1/wallet/balance", Duration.ofSeconds(30));
    }

    public Map<String, Object> models() throws IOException, InterruptedException {
        return get("/v1/models", Duration.ofSeconds(30));
    }

    /** Bảng giá công khai (không cần key): {data:[{model_name, description, specs:{type, durations, resolutions, ratios, max_images…}, tags, model_price}]} – model đang bảo trì không có trong bảng. */
    public Map<String, Object> pricing() throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + "/api/pricing")).header("Accept", "application/json");
        if (key != null && !key.isBlank()) b = auth(b);
        return handle(http.send(b.timeout(Duration.ofSeconds(30)).GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    /**
     * Tải video đã xong vào target (ghi file tạm rồi đổi tên). url = link trong phản hồi task (null → /v1/videos/{id}/content).
     * Theo tối đa 5 redirect; sang máy chủ khác thì bỏ key.
     */
    public void download(String id, String url, Path target) throws IOException, InterruptedException {
        URI home = URI.create(baseUrl);
        URI uri = url != null && !url.isBlank() ? resolveLink(home, url) : URI.create(baseUrl + "/v1/videos/" + enc(id) + "/content");
        HttpResponse<InputStream> res = null;
        for (int hop = 0; hop <= 5; hop++) {
            HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(15)).GET();
            if (sameOrigin(uri, home)) auth(b);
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
            throw error(res.statusCode(), text, null);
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
            throw new IOException("888API trả về file video rỗng");
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Link video / ảnh 888API trả về → link tuyệt đối. Từ 25/12/2026 888API trả {@code url} tương đối ("/v1/videos/{id}/content"),
     * đưa thẳng vào HttpRequest thì lỗi "URI with undefined scheme". "/x" → theo máy chủ 888API, "//cdn/x" → https://cdn/x,
     * link tuyệt đối giữ nguyên. Link hỏng → Api888Exception (status 0) để bên gọi chuyển sang /v1/videos/{id}/content.
     */
    static URI resolveLink(URI home, String url) throws Api888Exception {
        URI uri;
        try {
            String h = home.toString();
            uri = URI.create(h.endsWith("/") ? h : h + "/").resolve(url.trim()); // gốc phải có "/" – "https://a".resolve("b") ra "https://ab"
        } catch (IllegalArgumentException e) {
            throw new Api888Exception(0, "bad_url", "888API trả link không hợp lệ: " + cut(url), null);
        }
        String s = uri.getScheme();
        if (s == null || uri.getHost() == null || !(s.equalsIgnoreCase("https") || s.equalsIgnoreCase("http"))) {
            throw new Api888Exception(0, "bad_url", "888API trả link không hợp lệ: " + cut(url), null);
        }
        return uri;
    }

    static boolean sameOrigin(URI a, URI b) {
        return Objects.equals(lower(a.getScheme()), lower(b.getScheme())) && Objects.equals(lower(a.getHost()), lower(b.getHost()))
                && port(a) == port(b);
    }

    private static String lower(String s) {
        return s == null ? null : s.toLowerCase(java.util.Locale.ROOT);
    }

    private static int port(URI u) {
        return u.getPort() != -1 ? u.getPort() : "https".equalsIgnoreCase(u.getScheme()) ? 443 : 80;
    }

    // ---------- HTTP ----------

    private HttpRequest.Builder auth(HttpRequest.Builder b) {
        return b.header("Authorization", "Bearer " + key);
    }

    private Map<String, Object> get(String path, Duration timeout) throws IOException, InterruptedException {
        HttpRequest req = auth(HttpRequest.newBuilder(URI.create(baseUrl + path))).timeout(timeout).GET().build();
        return handle(http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> handle(HttpResponse<String> res) throws IOException {
        if (res.statusCode() / 100 != 2) {
            Integer retry = res.headers().firstValue("Retry-After").map(v -> {
                try {
                    return Integer.parseInt(v.trim());
                } catch (NumberFormatException e) {
                    return null;
                }
            }).orElse(null);
            throw error(res.statusCode(), res.body(), retry);
        }
        try {
            Object v = Json.parse(res.body() == null || res.body().isBlank() ? "{}" : res.body());
            return v instanceof Map ? (Map<String, Object>) v : Map.of("data", v);
        } catch (IllegalArgumentException e) {
            throw new IOException("Phản hồi 888API không phải JSON: " + cut(res.body()), e);
        }
    }

    /** Lỗi không có mẫu JSON cố định trong tài liệu: thử error.message / error.code / message / msg / detail, không có thì lấy nguyên văn. */
    static Api888Exception error(int status, String body, Integer retryAfter) {
        String msg = null;
        String code = null;
        if (body != null && body.stripLeading().startsWith("<")) { // trang lỗi HTML của nginx (vd "429 Too Many Requests")
            java.util.regex.Matcher t = java.util.regex.Pattern.compile("(?is)<title>(.*?)</title>").matcher(body);
            String title = t.find() ? t.group(1).strip() : "";
            return new Api888Exception(status, null, defaultMessage(status) + (title.isEmpty() ? "" : " (" + title + ")"), retryAfter);
        }
        try {
            Object v = Json.parse(body == null || body.isBlank() ? "{}" : body);
            Object err = Json.path(v, "error");
            if (err instanceof Map) {
                msg = Json.str(err, "message");
                code = Json.str(err, "code");
                if (code == null) code = Json.str(err, "type");
            } else if (err instanceof String s && !s.isBlank()) {
                code = s.matches("[A-Za-z_]+") ? s : null;
                msg = s;
            }
            for (String k : new String[] {"message", "msg", "detail"}) {
                if (msg != null && !msg.isBlank()) break;
                Object m = Json.path(v, k);
                if (m instanceof String s && !s.isBlank()) msg = s;
            }
            if (code == null) code = Json.str(v, "code");
            if (retryAfter == null) {
                Long r = Json.lng(v, "retry_after");
                if (r != null) retryAfter = r.intValue();
            }
        } catch (IllegalArgumentException | ClassCastException ignored) {
            msg = cut(body);
        }
        if (msg == null || msg.isBlank()) msg = defaultMessage(status);
        if (code != null && !msg.contains(code)) msg = code + " – " + msg;
        return new Api888Exception(status, code, msg, retryAfter);
    }

    static String defaultMessage(int status) {
        return switch (status) {
            case 400, 422 -> "Tham số không hợp lệ (model, thời lượng, tỉ lệ, prompt hoặc link ảnh)";
            case 401 -> "API key 888API sai hoặc đã bị xoá";
            case 403 -> "Key không có quyền dùng model này";
            case 402 -> "Không đủ số dư / hạn mức key";
            case 404 -> "Không tìm thấy task";
            case 410 -> "Task / kết quả đã hết hạn";
            case 429 -> "Gửi quá nhanh";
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
