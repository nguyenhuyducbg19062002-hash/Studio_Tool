package ark.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ark.desktop.AppVersion;
import ark.desktop.DesktopLauncher;
import ark.desktop.DesktopShell;
import lombok.extern.slf4j.Slf4j;

/**
 * Tự cập nhật qua GitHub Releases: đọc bản phát hành mới nhất của repo, có file StudioTool-Setup-x.y.z.exe với số phiên bản
 * lớn hơn bản đang chạy → cho tải về %USERPROFILE%/.studio-tool/updates (kiểm tra kích thước + SHA-256 GitHub ghi kèm),
 * rồi chạy Setup im lặng: Setup tự tắt app này (API /app/quit), cài đè, xoá bản cũ và mở lại app (/RESTARTAPP=1).
 * Chỉ bản desktop Windows mới cài được; chạy từ mã nguồn thì chỉ báo có bản mới.
 */
@Slf4j
@Service
public class UpdateService {
    static final Pattern SETUP_ASSET = Pattern.compile("(?i)^StudioTool-Setup-([0-9][0-9.]*)\\.exe$");

    public enum State { IDLE, DOWNLOADING, READY, INSTALLING, ERROR }

    /** Bản phát hành mới nhất đọc được từ GitHub (null nếu chưa kiểm tra / lỗi). */
    public record Release(String version, String tag, String notes, String publishedAt, String pageUrl,
            String assetName, String downloadUrl, long size, String sha256) {}

    public record Status(String current, String latest, boolean available, boolean canInstall, State state,
            long downloaded, long size, String notes, String publishedAt, String pageUrl, String error,
            Instant checkedAt, List<String> busy) {}

    private final ObjectMapper json;
    private final ObjectProvider<DesktopShell> shell;
    private final String repo;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private volatile Release latest;
    private volatile Instant checkedAt;
    private volatile State state = State.IDLE;
    private volatile long downloaded;
    private volatile String error;
    private volatile Path readyFile;
    /** Phiên bản của readyFile (file Setup đã tải xong). */
    private volatile String readyVersion;
    private volatile Instant installStartedAt;
    /** Setup đang chạy (lần bấm Cài đặt gần nhất) – không chạy Setup thứ hai khi Setup trước chưa thoát. */
    private volatile Process installer;

    /** Setup chạy quá lâu mà app vẫn sống (Setup bị chặn / treo) → coi như lỗi, cho bấm cài lại. */
    static final Duration INSTALL_TIMEOUT = Duration.ofMinutes(10);

    /** Địa chỉ đọc bản phát hành mới nhất + tiền tố URL file được phép tải (đổi được để thử nghiệm với máy chủ giả). */
    private final String apiUrl;
    private final String downloadPrefix;
    private final ReleasePageReader releasePage;

    public UpdateService(ObjectMapper json, ObjectProvider<DesktopShell> shell,
            @Value("${app.update.repo:nguyenhuyducbg19062002-hash/Studio_Tool}") String repo,
            @Value("${app.update.api-url:}") String apiUrl,
            @Value("${app.update.download-prefix:}") String downloadPrefix,
            @Value("${app.update.page-url:}") String pageUrl) {
        this.json = json;
        this.shell = shell;
        this.repo = repo;
        this.apiUrl = apiUrl.isBlank() ? "https://api.github.com/repos/" + repo + "/releases/latest" : apiUrl;
        this.downloadPrefix = downloadPrefix.isBlank() ? defaultPrefix(repo) : downloadPrefix;
        this.releasePage = new ReleasePageReader(http, pageUrl.isBlank() ? "https://github.com/" + repo : pageUrl, this.downloadPrefix);
    }

    static String defaultPrefix(String repo) {
        return "https://github.com/" + repo + "/releases/download/";
    }

    // ---------- kiểm tra ----------

    /** Lúc mở app (sau 20 giây) và mỗi 30 phút (GitHub cho 60 lần hỏi / giờ / mạng) – chỉ bản desktop. */
    @Scheduled(initialDelay = 20_000, fixedDelay = 30 * 60_000L)
    public void scheduledCheck() {
        if (!Boolean.getBoolean("ark.desktop")) return;
        try {
            check();
            // tải sẵn ở nền → bấm Cập nhật là cài ngay, không phải chờ tải ~120 MB
            if (state == State.IDLE && status().available() && canInstall()) download();
        } catch (Exception e) {
            log.info("Update check failed: {}", e.getMessage());
        }
    }

    public synchronized Status check() throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(apiUrl))
                .timeout(Duration.ofSeconds(20)).header("Accept", "application/vnd.github+json")
                .header("User-Agent", "StudioTool-Updater").GET().build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        checkedAt = Instant.now();
        if (r.statusCode() == 404) { // chưa có bản phát hành nào
            latest = null;
            return status();
        }
        if (r.statusCode() == 403 || r.statusCode() == 429) {
            latest = latestFromPage(r);
        } else if (r.statusCode() != 200) {
            throw new IOException("GitHub trả về HTTP " + r.statusCode());
        } else {
            latest = parseRelease(json.readTree(r.body()), downloadPrefix);
        }
        // đã tải xong bản cũ hơn (vd 2.1.6) mà GitHub giờ có bản mới hơn (2.1.7) → hiện lại nút Tải về, không cài nhầm bản cũ
        if (latest != null && !readyFor(latest) && (state == State.READY || (state == State.ERROR && readyVersion != null))) {
            // kể cả lần cài trước lỗi (ERROR) với file Setup cũ: hiện "Có bản mới" của bản mới nhất thay vì lỗi cũ
            state = State.IDLE;
            error = null;
        }
        if (latest != null && isNewer(latest.version(), AppVersion.version()) && state == State.IDLE) {
            log.info("Update available: {} -> {}", AppVersion.version(), latest.version());
        }
        return status();
    }

    /** API hết lượt hỏi → đọc trang web Releases; trang cũng lỗi thì báo dễ hiểu kèm giờ thử lại. */
    private Release latestFromPage(HttpResponse<String> limited) throws IOException, InterruptedException {
        try {
            Release r = releasePage.latest();
            Release old = latest;
            // cùng bản đã đọc được từ API trước đó → giữ lại vì có ghi chú phát hành
            return old != null && old.version().equals(r.version()) ? old : r;
        } catch (IOException e) {
            log.info("Release page fallback failed: {}", e.getMessage());
            throw new IOException(limitMessage(limited.headers().firstValue("X-RateLimit-Reset").orElse(null), ZoneId.systemDefault()));
        }
    }

    static String limitMessage(String resetEpoch, ZoneId zone) {
        String when = "ít phút nữa";
        if (resetEpoch != null && resetEpoch.matches("\\d{1,11}")) {
            when = "sau " + DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(Instant.ofEpochSecond(Long.parseLong(resetEpoch)));
        }
        return "GitHub đang tạm giới hạn lượt hỏi từ mạng này (hay gặp khi bật VPN / WARP hoặc dùng chung mạng) – thử lại " + when
                + ". App vẫn dùng bình thường.";
    }

    /** Bản phát hành có file Setup hợp lệ (null nếu không có). */
    static Release parseRelease(JsonNode rel, String allowedPrefix) {
        if (rel == null || rel.path("draft").asBoolean() || rel.path("prerelease").asBoolean()) return null;
        for (JsonNode a : rel.path("assets")) {
            String name = a.path("name").asText();
            var m = SETUP_ASSET.matcher(name);
            if (!m.matches()) continue;
            String url = a.path("browser_download_url").asText();
            // chỉ tải đúng file của repo này trên github.com
            if (!url.startsWith(allowedPrefix)) continue;
            String digest = a.path("digest").asText("");
            String sha = digest.toLowerCase().startsWith("sha256:") ? digest.substring(7).toLowerCase() : null;
            return new Release(m.group(1), rel.path("tag_name").asText(), rel.path("body").asText(""),
                    rel.path("published_at").asText(null), rel.path("html_url").asText(null), name, url,
                    a.path("size").asLong(), sha);
        }
        return null;
    }

    /** a mới hơn b? So từng phần số: 2.1.10 > 2.1.9; "dev" (chạy từ mã nguồn) coi như cũ nhất. */
    public static boolean isNewer(String a, String b) {
        int[] x = parse(a), y = parse(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? x[i] : 0, q = i < y.length ? y[i] : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    private static int[] parse(String v) {
        if (v == null) return new int[0];
        String[] parts = v.replaceFirst("^[vV]", "").split("[.+-]");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException e) {
                return java.util.Arrays.copyOf(out, i);
            }
        }
        return out;
    }

    public Status status() {
        expireInstall();
        Release l = latest;
        boolean available = l != null && isNewer(l.version(), AppVersion.version());
        DesktopShell s = shell.getIfAvailable();
        return new Status(AppVersion.version(), l == null ? null : l.version(), available, canInstall(), state,
                downloaded, l == null ? 0 : l.size(), l == null ? null : l.notes(), l == null ? null : l.publishedAt(),
                l == null ? null : l.pageUrl(), error, checkedAt, s == null ? List.of() : s.busy());
    }

    private boolean canInstall() {
        return shell.getIfAvailable() != null && System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    // ---------- tải về ----------

    public synchronized Status download() {
        Release l = latest;
        if (l == null || !isNewer(l.version(), AppVersion.version())) throw new IllegalStateException("Không có bản mới để tải");
        expireInstall();
        if (state == State.DOWNLOADING || state == State.INSTALLING) return status();
        // đã tải xong đúng bản mới nhất → khỏi tải lại; tải bản cũ hơn (vd 2.1.6 rồi GitHub có 2.1.7) → tải bản mới
        if (readyFor(l)) {
            if (state == State.ERROR) { // cài lỗi (Setup bị chặn…) → file vẫn dùng được, bấm Tải lại = sẵn sàng cài lại
                state = State.READY;
                error = null;
            }
            return status();
        }
        state = State.DOWNLOADING;
        downloaded = 0;
        error = null;
        Thread t = new Thread(() -> doDownload(l), "ark-update-download");
        t.setDaemon(true);
        t.start();
        return status();
    }

    private void doDownload(Release l) {
        Path dir = DesktopLauncher.home().resolve("updates");
        Path target = dir.resolve(l.assetName());
        Path part = dir.resolve(l.assetName() + ".part");
        try {
            Files.createDirectories(dir);
            cleanOld(dir, l.assetName());
            if (l.sha256() != null && Files.isRegularFile(target) && l.sha256().equals(sha256(target))) {
                // đã tải sẵn ở lần mở app trước mà chưa cài → dùng lại, không tải nữa
                downloaded = Files.size(target);
                readyFile = target;
                readyVersion = l.version();
                state = State.READY;
                log.info("Update {} already downloaded: {}", l.version(), target);
                return;
            }
            HttpRequest req = HttpRequest.newBuilder(URI.create(l.downloadUrl())).timeout(Duration.ofMinutes(30))
                    .header("User-Agent", "StudioTool-Updater").GET().build();
            HttpResponse<InputStream> r = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() != 200) throw new IOException("Tải về lỗi HTTP " + r.statusCode());
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(part)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    sha.update(buf, 0, n);
                    downloaded += n;
                }
            }
            if (l.size() > 0 && Files.size(part) != l.size()) {
                throw new IOException("File tải về không đủ (" + Files.size(part) + "/" + l.size() + " byte) – thử tải lại");
            }
            String got = HexFormat.of().formatHex(sha.digest());
            if (l.sha256() != null && !l.sha256().equals(got)) {
                throw new IOException("Mã kiểm tra SHA-256 không khớp – file tải về bị hỏng, thử tải lại");
            }
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
            readyFile = target;
            readyVersion = l.version();
            state = State.READY;
            log.info("Update {} downloaded: {} ({} bytes, sha256 {})", l.version(), target, downloaded, got);
        } catch (Exception e) {
            log.warn("Update download failed: {}", e.toString());
            error = e.getMessage() == null ? e.toString() : e.getMessage();
            state = State.ERROR;
            try {
                Files.deleteIfExists(part);
            } catch (IOException ignored) {
                // file .part sẽ bị xoá ở lần tải sau
            }
        }
    }

    static String sha256(Path file) throws IOException, java.security.NoSuchAlgorithmException {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) sha.update(buf, 0, n);
        }
        return HexFormat.of().formatHex(sha.digest());
    }

    /** Xoá file Setup của các lần cập nhật trước (giữ lại file đang tải). */
    private static void cleanOld(Path dir, String keep) {
        try (var files = Files.list(dir)) {
            files.filter(p -> !p.getFileName().toString().equals(keep)).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // đang bị giữ (Avast quét…) → lần sau xoá
                }
            });
        } catch (IOException ignored) {
            // thư mục chưa có
        }
    }

    // ---------- cài đặt ----------

    /**
     * Chạy Setup im lặng (có cửa sổ tiến trình). /FASTUPDATE=1: giao diện bản này biết tự tải lại khi app mở lại, nên Setup tắt app
     * thẳng qua API (không qua PowerShell), giữ cửa sổ đang mở, mở app trước rồi mới dọn bản cũ. Setup gọi /app/quit để app này thoát gọn, cài đè rồi mở lại app.
     */
    public synchronized Status install() throws IOException {
        if (!canInstall()) throw new IllegalStateException("Chỉ bản app desktop Windows mới tự cài được – tải file Setup ở trang GitHub");
        expireInstall();
        Process prev = installer;
        if (prev != null && prev.isAlive()) {
            throw new IllegalStateException("Trình cài lần trước vẫn đang chạy – chờ nó xong (hoặc tắt StudioTool-Setup trong Task Manager) rồi bấm lại");
        }
        if (state != State.READY || readyFile == null || !Files.isRegularFile(readyFile)) {
            throw new IllegalStateException("Chưa tải xong bản mới");
        }
        Release l = latest;
        if (l != null && isNewer(l.version(), AppVersion.version()) && !readyFor(l)) {
            // file đã tải là bản cũ hơn bản mới nhất → tải lại, không cài nhầm bản cũ
            state = State.IDLE;
            return download();
        }
        Path logFile = DesktopLauncher.home().resolve("logs").resolve("update-setup.log");
        Process p = new ProcessBuilder(readyFile.toString(), "/SILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/RESTARTAPP=1",
                "/FASTUPDATE=1", "/LOG=" + logFile).directory(readyFile.getParent().toFile()).start();
        installer = p;
        state = State.INSTALLING;
        installStartedAt = Instant.now();
        // Setup chạy được thì tự tắt app này trước khi thoát. Setup thoát mà app này vẫn sống:
        //  - mã 0: đã cài xong nhưng app này không phải bản Setup tắt (vd bản "Chạy thử" ở thư mục khác) → báo mở bản đã cài
        //  - mã khác 0: cài không thành (bị chặn / huỷ / lỗi) → cho thử lại
        p.onExit().thenAccept(done -> {
            synchronized (this) {
                if (installer != done || state != State.INSTALLING) return; // Setup của lần bấm khác / đã hết hạn
                int code = done.exitValue();
                if (code == 0) {
                    error = "Đã cài xong bản mới – thoát app này (biểu tượng khay hệ thống › Thoát) rồi mở Studio Tool từ biểu tượng trên Desktop.";
                    log.info("Update installer finished but this instance was not restarted");
                } else {
                    error = "Cài bản mới không thành (mã thoát " + code + ") – phần mềm diệt virus có thể đã chặn file Setup."
                            + " Bấm Tải lại rồi Cài đặt để thử lại, hoặc xem " + logFile;
                    log.warn("Update installer exited {} without restarting the app", code);
                }
                state = State.ERROR;
            }
        });
        log.info("Update installer started: {}", readyFile);
        return status();
    }

    /** readyFile là file Setup đã tải xong của đúng bản l. */
    private boolean readyFor(Release l) {
        return l != null && readyFile != null && Files.isRegularFile(readyFile) && l.version().equals(readyVersion)
                && readyFile.getFileName().toString().equals(l.assetName());
    }

    /**
     * INSTALLING quá INSTALL_TIMEOUT mà app vẫn chạy → ERROR (trước đây kẹt mãi, ẩn nút tải / cài). Không khoá: status() gọi hàm
     * này mỗi lần giao diện hỏi, không được chờ check() đang giữ khoá trong lúc gọi GitHub (tới 20 giây).
     */
    private void expireInstall() {
        Instant t = installStartedAt;
        if (state == State.INSTALLING && t != null && t.plus(INSTALL_TIMEOUT).isBefore(Instant.now())) {
            error = "Cài bản mới quá " + INSTALL_TIMEOUT.toMinutes() + " phút chưa xong – bấm Tải lại rồi Cài đặt để thử lại";
            state = State.ERROR;
        }
    }
}
