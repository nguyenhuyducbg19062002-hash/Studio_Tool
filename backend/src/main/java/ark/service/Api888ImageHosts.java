package ark.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import ark.config.Config;
import ark.service.api888.Api888Accounts;
import ark.service.api888.Api888Pool;
import ark.entity.GeneratedFile;
import ark.integration.api888.Api888Client;
import ark.integration.byteplus.Json;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Chỗ đặt link ảnh tham chiếu công khai cho 888API: Litterbox, tmpfile.link, pomf (lain / uguu), TOS; thứ tự thử và đổi chỗ khi 888API không tải được.
 * Tách từ Api888Service.java ngày 25/12/2026 (giữ nguyên logic).
 */
final class Api888ImageHosts {
    private final Api888Service sr;

    Api888ImageHosts(Api888Service sr) {
        this.sr = sr;
    }

    /**
     * Litterbox (litterbox.catbox.moe): ai có link đều xem được, tự xoá sau 72 giờ. Chỉ dùng khi người dùng chọn.
     * Máy chủ hay lỗi tạm (5xx / 412 "No file!") → thử 3 lần, nghỉ 3s rồi 8s.
     */
    static String litterbox(Path p) throws IOException, InterruptedException {
        byte[] file = readImage(p);
        String name = safeName(p);
        IOException last = null;
        for (long w : new long[] {0, 3000, 8000}) {
            if (w > 0) Thread.sleep(w);
            try {
                HttpResponse<String> res = new Api888Service.Multipart()
                        .field("reqtype", "fileupload").field("time", "72h").file("fileToUpload", name, file)
                        .post("https://litterbox.catbox.moe/resources/internals/api.php");
                String text = res.body() == null ? "" : res.body().trim();
                if (res.statusCode() / 100 == 2 && text.startsWith("https://")) return text;
                last = new IOException("Litterbox không nhận ảnh (HTTP " + res.statusCode() + detail(text) + ")");
                int sc = res.statusCode();
                if (sc / 100 == 4 && sc != 412 && sc != 429 && sc != 408) break; // lỗi do yêu cầu – thử lại vô ích
            } catch (IOException e) {
                last = new IOException("Litterbox lỗi mạng: " + reason(e), e);
            }
        }
        throw last;
    }
    /**
     * Thứ tự chỗ để ảnh khi 888API đã không đọc được link của ảnh {@code skip} lần: bắt đầu từ chỗ thứ {@code skip} trong vòng
     * Litterbox → tmpfile.link → lain.la → uguu.se (→ TOS nếu có AK/SK), các chỗ còn lại làm dự phòng.
     */
    List<Api888Service.Fallback> rotation(int skip, GeneratedFile f) {
        List<Api888Service.Fallback> ring = new ArrayList<>();
        ring.add(new Api888Service.Fallback(Api888Service.LITTERBOX, Api888ImageHosts::litterbox, Duration.ofHours(72)));
        ring.addAll(Api888Service.FALLBACKS);
        if (sr.assetLibrary.hasKeys()) ring.add(new Api888Service.Fallback("TOS", p -> tosUpload(f), Duration.ofHours(48)));
        return rotate(ring, skip);
    }
    /** Đưa các chỗ có tên trong {@code names} xuống cuối danh sách (giữ thứ tự còn lại). */
    static <T> List<T> demote(List<T> order, java.util.function.Function<T, String> name, List<String> names) {
        List<T> head = new ArrayList<>(), tail = new ArrayList<>();
        for (T fb : order) (names.contains(name.apply(fb)) ? tail : head).add(fb);
        head.addAll(tail);
        return head;
    }
    /** Vòng chỗ để ảnh bắt đầu từ chỗ thứ skip (mod số chỗ). */
    static <T> List<T> rotate(List<T> ring, int skip) {
        List<T> out = new ArrayList<>();
        for (int i = 0; i < ring.size(); i++) out.add(ring.get((skip + i) % ring.size()));
        return out;
    }
    /** Link TOS có chữ ký 48 giờ (TOS chưa bật / lỗi → IOException để thử chỗ kế tiếp). */
    String tosUpload(GeneratedFile f) throws IOException {
        try {
            return sr.assetLibrary.tosUrl(f, "ark-studio/888/relink", Duration.ofHours(48), s -> { });
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("TOS: " + e.getMessage(), e);
        }
    }
    /**
     * tmpfile.link: dịch vụ tạm miễn phí, link HTTPS công khai trỏ thẳng tới file, tự xoá sau 7 ngày – dự phòng số 1 khi Litterbox
     * sập (28/12/2026: Litterbox lỗi 500, lain.la từ chối app 403, uguu.se mất tên miền → mọi clip 888API dừng).
     */
    static String tmpfile(Path p) throws IOException, InterruptedException {
        return upload(p, "tmpfile.link", "https://tmpfile.link/api/upload", "file", "downloadLink");
    }
    /** pomf2.lain.la (kiểu pomf): link HTTPS công khai trỏ thẳng tới file ảnh – dự phòng khi Litterbox sập. */
    static String lain(Path p) throws IOException, InterruptedException {
        return pomf(p, "pomf2.lain.la", "https://pomf2.lain.la/upload.php");
    }
    /** uguu.se: dịch vụ tạm miễn phí, link HTTPS công khai tự xoá sau 3 giờ – dự phòng khi Litterbox sập. */
    static String uguu(Path p) throws IOException, InterruptedException {
        return pomf(p, "uguu.se", "https://uguu.se/upload");
    }
    /** Tải lên máy chủ kiểu pomf (trường files[], trả JSON có "url"). */
    static String pomf(Path p, String label, String endpoint) throws IOException, InterruptedException {
        return upload(p, label, endpoint, "files[]", "url");
    }
    /** Link HTTPS ở trường {@code key} của JSON trả về; không có → null. */
    static String jsonLink(String text, String key) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\"" + java.util.regex.Pattern.quote(key) + "\"\\s*:\\s*\"(https:[^\"]+)\"").matcher(text);
        return m.find() ? m.group(1).replace("\\/", "/") : null;
    }
    /** Lý do lỗi mạng; ConnectException… hay không có nội dung → ghi tên lỗi thay vì "null". */
    static String reason(IOException e) {
        return e.getMessage() == null || e.getMessage().isBlank() ? "không kết nối được (" + e.getClass().getSimpleName() + ")" : e.getMessage();
    }
    /** Tải file lên bằng multipart (trường {@code field}), lấy link ở trường JSON {@code key}. */
    private static String upload(Path p, String label, String endpoint, String field, String key) throws IOException, InterruptedException {
        byte[] file = readImage(p);
        String name = safeName(p);
        IOException last = null;
        for (long w : new long[] {0, 3000}) {
            if (w > 0) Thread.sleep(w);
            try {
                HttpResponse<String> res = new Api888Service.Multipart().file(field, name, file).post(endpoint);
                String text = res.body() == null ? "" : res.body().trim();
                if (res.statusCode() / 100 == 2) {
                    String link = jsonLink(text, key);
                    if (link != null) return link;
                }
                last = new IOException(label + " không nhận ảnh (HTTP " + res.statusCode() + detail(text) + ")");
                int sc = res.statusCode();
                if (sc / 100 == 4 && sc != 429 && sc != 408) break; // bị từ chối – thử lại vô ích
            } catch (IOException e) {
                last = new IOException(label + " lỗi mạng: " + reason(e), e);
            }
        }
        throw last;
    }
    static byte[] readImage(Path p) throws IOException {
        if (!Files.isRegularFile(p)) throw new IllegalArgumentException(p.getFileName() + " không còn trên máy");
        return Files.readAllBytes(p);
    }
    static String safeName(Path p) {
        return p.getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_");
    }
    static String detail(String text) {
        String d = Api888Service.shortBody(text);
        return d.isEmpty() ? "" : ": " + d;
    }
}
