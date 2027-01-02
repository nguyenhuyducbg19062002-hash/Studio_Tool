package ark.integration.oneroute;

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

import ark.integration.byteplus.Json;

/**
 * Client 1Route (tài liệu doc.1route.dev / video-doc.1route.dev, 23/12/2026). Xác thực "Authorization: Bearer KEY".
 *
 * <p>Video (video.1route.dev): POST /v1/videos → {id, status}; GET /v1/videos/{id} (queued / in_progress / completed / failed /
 * expired; link ở url hoặc metadata.url); GET /v1/videos/{id}/content (mp4, 410 khi hết hạn). Không có lệnh huỷ.
 * <p>Ảnh (api.1route.dev, Studio bất đồng bộ): POST /api/v1/images/generations/jobs hoặc /edits/jobs → 202 {jobId};
 * GET /api/v1/images/jobs/{id} (phase queued / running / completed / failed / cancelled); GET …/result?response_format=url.
 * Không gửi key sang máy chủ khác khi theo redirect (link ký sẵn).
 */
public final class OneRouteClient {
    public static final String VIDEO_BASE = "https://video.1route.dev";
    public static final String IMAGE_BASE = "https://api.1route.dev";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final String baseUrl;
    private final String key;

    public OneRouteClient(String baseUrl, String key) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.key = key;
    }

    // ---------- video ----------

    public Map<String, Object> createVideo(Map<String, Object> body) throws IOException, InterruptedException {
        return send("POST", "/v1/videos", body, null, Duration.ofSeconds(90));
    }

    public Map<String, Object> video(String id) throws IOException, InterruptedException {
        return send("GET", "/v1/videos/" + enc(id), null, null, Duration.ofSeconds(30));
    }

    public Map<String, Object> models() throws IOException, InterruptedException {
        return send("GET", "/v1/models", null, null, Duration.ofSeconds(30));
    }

    // ---------- ảnh (Studio bất đồng bộ) ----------

    /** Gửi job ảnh: edits=true khi có ảnh tham chiếu (images[].dataUrl / url). Trả {jobId, phase…}. */
    public Map<String, Object> submitImageJob(boolean edits, Map<String, Object> body, String idempotencyKey)
            throws IOException, InterruptedException {
        return send("POST", edits ? "/api/v1/images/edits/jobs" : "/api/v1/images/generations/jobs", body, idempotencyKey, Duration.ofMinutes(5));
    }

    public Map<String, Object> imageJob(String jobId) throws IOException, InterruptedException {
        return send("GET", "/api/v1/images/jobs/" + enc(jobId), null, null, Duration.ofSeconds(30));
    }

    public Map<String, Object> imageJobResult(String jobId) throws IOException, InterruptedException {
        return send("GET", "/api/v1/images/jobs/" + enc(jobId) + "/result?response_format=url", null, null, Duration.ofMinutes(2));
    }

    // ---------- HTTP ----------

    @SuppressWarnings("unchecked")
    private Map<String, Object> send(String method, String path, Object body, String idem, Duration timeout)
            throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(timeout)
                .header("Authorization", "Bearer " + key).header("Accept", "application/json");
        if (idem != null) b.header("Idempotency-Key", idem);
        if (body != null) b.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(Json.write(body)));
        else b.method(method, HttpRequest.BodyPublishers.noBody());
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (r.statusCode() / 100 != 2) throw error(r.statusCode(), r.body(), r.headers().firstValue("Retry-After").orElse(null));
        Object o = r.body() == null || r.body().isBlank() ? Map.of() : Json.parseAnswer("1Route", r.body());
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of("data", o);
    }

    /** Tải file (video / ảnh): link ký sẵn thì không kèm key; link của 1Route (…/content) thì kèm key. Tự theo redirect. */
    public void download(String url, Path target) throws IOException, InterruptedException {
        URI uri = URI.create(url);
        URI home = URI.create(baseUrl);
        HttpResponse<InputStream> res = null;
        for (int hop = 0; hop <= 5; hop++) {
            HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(15)).GET();
            if (uri.getHost() != null && uri.getHost().equalsIgnoreCase(home.getHost())) b.header("Authorization", "Bearer " + key);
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
        } catch (IOException | RuntimeException e) { // đứt giữa chừng: không để file .part dở trong thư mục người dùng
            Files.deleteIfExists(tmp);
            throw e;
        }
        if (Files.size(tmp) == 0) {
            Files.deleteIfExists(tmp);
            throw new IOException("1Route trả file rỗng: " + url);
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /** {error:{message, code, type}} hoặc {message, code}. */
    static OneRouteException error(int status, String text, String retryAfter) {
        String msg = null, code = null;
        try {
            Object o = Json.parse(text);
            Object e = Json.path(o, "error");
            if (e instanceof Map) {
                msg = Json.str(e, "message");
                code = Json.str(e, "code");
                if (code == null) code = Json.str(e, "type");
            } else if (e instanceof String s) {
                msg = s;
            }
            if (msg == null) msg = Json.str(o, "message");
            if (code == null) code = Json.str(o, "code");
        } catch (Exception ignored) {
            // không phải JSON
        }
        if (msg == null || msg.isBlank()) msg = text == null || text.isBlank() ? "HTTP " + status : text.length() > 300 ? text.substring(0, 300) : text;
        String hint = switch (status) {
            case 401 -> " (key 1Route sai hoặc đã bị xoá)";
            case 403 -> " (hết số dư / hạn mức key, hoặc key không thuộc nhóm này)";
            case 520, 521, 522, 523, 524 -> " (Cloudflare của 1Route: máy chủ 1Route quá tải / trả lời chậm quá 100 giây)";
            default -> "";
        };
        Integer ra = null;
        try {
            if (retryAfter != null) ra = Integer.parseInt(retryAfter.trim());
        } catch (NumberFormatException ignored) {
            // dạng ngày giờ
        }
        return new OneRouteException(status, code, msg + hint, ra);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
