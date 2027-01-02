package ark.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Đăng nhập + khóa máy của App Manager (bản gốc: App-Manager/client-java/LicenseClient.java — PAM Studio và Studio Tool mỗi app
 * giữ một bản chép, chỉ đổi dòng package; sửa thì sửa bản gốc rồi chép lại cho cả hai).
 *
 * - Đăng nhập 1 lần: máy chủ gắn tài khoản với mã phần cứng của máy, trả khóa đăng nhập + giấy phép ký số (Ed25519).
 *   Lưu ở %APPDATA%\AppManager\<app>.json (ngoài thư mục app: cập nhật / cài lại không mất).
 * - Mỗi lần mở app và định kỳ: hỏi máy chủ; còn quyền thì nhận giấy phép mới. Máy chủ từ chối rõ (401/403 kèm "code" của
 *   App Manager: khóa, bỏ quyền, gỡ máy) thì xóa khóa đăng nhập, app hiện màn đăng nhập. Trang lỗi, trang của nhà mạng,
 *   giấy phép sai chữ ký / đã hết hạn thì coi như chưa hỏi được máy chủ: giữ phiên và giấy phép đã lưu.
 * - Mất mạng: dùng giấy phép đã lưu nếu chữ ký đúng (khóa công khai gắn sẵn), đúng máy, đúng app, còn hạn (3 ngày từ lần kiểm cuối).
 *   Đồng hồ máy bị vặn lùi quá 1 giờ so với lần kiểm cuối thì bắt kết nối lại.
 */
public class LicenseClient {
    public enum State { OK, OFFLINE_OK, NEED_LOGIN, NEED_CHANGE }

    public record Status(State state, String message, String username, String displayName, String role, List<String> apps, long expiresAt) {
        public boolean allowed() { return state == State.OK || state == State.OFFLINE_OK; }
        /** đăng nhập bằng mật khẩu tạm — phải đổi mật khẩu mới vào được app */
        public boolean needChange() { return state == State.NEED_CHANGE; }
    }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long CLOCK_SKEW = 3600_000L;

    private final String app, server, version;
    private final PublicKey leaseKey;
    private final Path store;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private volatile String machineId;

    public LicenseClient(String app, String server, String publicKeyB64, String version) {
        this(app, server, publicKeyB64, version, defaultStore(app));
    }

    public LicenseClient(String app, String server, String publicKeyB64, String version, Path store) {
        this.app = app;
        this.server = server.replaceAll("/+$", "");
        this.version = version == null ? "" : version;
        this.store = store;
        try {
            this.leaseKey = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyB64.strip())));
        } catch (Exception e) {
            throw new IllegalStateException("Khóa công khai của App Manager không hợp lệ", e);
        }
    }

    public static Path defaultStore(String app) {
        String own = System.getProperty("app-manager.dir"); // test: không bao giờ đụng phiên đăng nhập thật của máy
        if (own != null) return Path.of(own).resolve(app + ".json");
        String base = System.getenv("APPDATA");
        Path dir = base == null || base.isBlank() ? Path.of(System.getProperty("user.home"), ".app-manager") : Path.of(base, "AppManager");
        return dir.resolve(app + ".json");
    }

    // ------------------------------------------------------------------ mã máy

    /** Mã phần cứng: SHA-256 của MachineGuid (Windows) + UUID bo mạch + số seri bo mạch + mã CPU. Giống nhau cho mọi app trên cùng máy. */
    public String machineId() {
        if (machineId != null) return machineId;
        List<String> parts = new ArrayList<>();
        parts.add(run("reg", "query", "HKLM\\SOFTWARE\\Microsoft\\Cryptography", "/v", "MachineGuid").replaceAll("(?s).*MachineGuid\\s+REG_SZ\\s+(\\S+).*", "$1"));
        parts.add(run("powershell", "-NoProfile", "-NonInteractive", "-Command",
                "$p=Get-CimInstance Win32_ComputerSystemProduct; $b=Get-CimInstance Win32_BaseBoard; $c=Get-CimInstance Win32_Processor | Select-Object -First 1; "
                        + "\"$($p.UUID)|$($b.SerialNumber)|$($c.ProcessorId)\""));
        String raw = String.join("|", parts).strip();
        if (raw.replace("|", "").isBlank()) raw = System.getenv().getOrDefault("COMPUTERNAME", "") + "|" + System.getProperty("user.name");
        machineId = sha256("app-manager-v1|" + raw.toLowerCase());
        return machineId;
    }

    public static String machineName() {
        String n = System.getenv("COMPUTERNAME");
        return n == null || n.isBlank() ? "may-khong-ten" : n;
    }

    private static String run(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return p.waitFor(20, TimeUnit.SECONDS) && p.exitValue() == 0 ? out.strip() : "";
        } catch (Exception e) {
            return "";
        }
    }

    static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ đăng nhập / kiểm quyền

    private static final String SERVER_TROUBLE = "Máy chủ đăng nhập đang trục trặc. Thử lại sau ít phút.";

    /** Đăng nhập bằng tài khoản do admin cấp. Lỗi (sai mật khẩu, máy khác, không có quyền app…) ném IllegalStateException với lời báo của máy chủ. */
    public synchronized Status login(String username, String password) throws Exception {
        ObjectNode b = JSON.createObjectNode().put("username", username).put("password", password).put("app", app)
                .put("machineId", machineId()).put("machineName", machineName()).put("appVersion", version);
        HttpResponse<String> r;
        try {
            r = post("/api/client/login", b);
        } catch (Exception e) {
            throw new IllegalStateException("Không kết nối được máy chủ đăng nhập. Kiểm tra mạng rồi thử lại.");
        }
        JsonNode j = parse(r.body());
        if (r.statusCode() != 200 || !j.path("ok").asBoolean())
            throw new IllegalStateException(j.path("error").asText(SERVER_TROUBLE));
        if (j.path("mustChange").asBoolean())   // mật khẩu tạm: chưa cấp khóa, phải đổi mật khẩu trước
            return new Status(State.NEED_CHANGE, j.path("message").asText("Mật khẩu tạm — đổi mật khẩu mới để vào app."), username, "", "", List.of(), 0);
        return saveSession(r, j, "Đã đăng nhập.");
    }

    /** Đổi mật khẩu khi đang bị buộc đổi (đăng nhập bằng mật khẩu tạm): đặt mật khẩu mới rồi vào app luôn. */
    public synchronized Status changePassword(String username, String currentPassword, String newPassword) throws Exception {
        ObjectNode b = JSON.createObjectNode().put("username", username).put("currentPassword", currentPassword).put("newPassword", newPassword)
                .put("app", app).put("machineId", machineId()).put("machineName", machineName()).put("appVersion", version);
        HttpResponse<String> r;
        try {
            r = post("/api/client/change-password", b);
        } catch (Exception e) {
            throw new IllegalStateException("Không kết nối được máy chủ đăng nhập. Kiểm tra mạng rồi thử lại.");
        }
        JsonNode j = parse(r.body());
        if (r.statusCode() != 200 || !j.path("ok").asBoolean())
            throw new IllegalStateException(j.path("error").asText(SERVER_TROUBLE));
        return saveSession(r, j, "Đã đổi mật khẩu.");
    }

    /** Lưu phiên mới; giấy phép không dùng được thì báo lỗi và giữ nguyên phiên đang có. */
    private Status saveSession(HttpResponse<String> r, JsonNode j, String msg) {
        if (j.path("token").asText().isBlank() || !freshLease(r, j)) {
            throw new IllegalStateException("Giấy phép máy chủ gửi không hợp lệ. Thử lại sau hoặc báo admin.");
        }
        Status s = fromLease(State.OK, j.path("lease"), msg);
        ObjectNode saved = JSON.createObjectNode();
        saved.put("token", j.path("token").asText());
        saved.set("lease", j.path("lease"));
        saved.put("checkedAt", System.currentTimeMillis());
        write(saved);
        return s;
    }

    /** Các code App Manager dùng khi thu quyền; code khác (giới hạn lượt gọi, cổng chặn của mạng) coi như chưa hỏi được máy chủ. */
    private static final java.util.Set<String> REVOKED = java.util.Set.of("BAD_TOKEN", "OTHER_MACHINE", "DISABLED", "NO_APP", "UNBOUND");

    String server() { return server; }

    /** Trên máy còn phiên đăng nhập đã lưu. */
    synchronized boolean hasSession() {
        JsonNode saved = read();
        return saved != null && !saved.path("token").asText().isBlank();
    }

    /** Hỏi máy chủ (dùng giấy phép đã lưu khi mất mạng). Gọi lúc mở app và định kỳ. */
    public synchronized Status check() {
        JsonNode saved = read();
        if (saved == null || saved.path("token").asText().isBlank()) return need(""); // chưa từng đăng nhập: không có gì để báo
        HttpResponse<String> r = null;
        try {
            r = post("/api/client/check", JSON.createObjectNode().put("token", saved.path("token").asText()).put("app", app)
                    .put("machineId", machineId()).put("appVersion", version));
        } catch (Exception ignored) {
        }
        // Chỉ tin câu trả lời thật của máy chủ quản lý: 200 phải kèm giấy phép đúng chữ ký và còn hạn, 401/403 phải kèm mã thu quyền.
        // Trang HTML (Wi-Fi bắt đăng nhập, proxy, Cloudflare báo lỗi…) coi như không kết nối được.
        JsonNode j = r == null ? JSON.createObjectNode() : parse(r.body());
        if (r != null && r.statusCode() == 200 && freshLease(r, j)) {
            ObjectNode next = (ObjectNode) saved.deepCopy();
            next.set("lease", j.path("lease"));
            next.put("checkedAt", System.currentTimeMillis());
            try {
                write(next);
            } catch (IllegalStateException e) { // ổ đĩa đầy / file bị giữ: máy chủ đã cho dùng, lần kiểm sau ghi lại
            }
            return fromLease(State.OK, j.path("lease"), "");
        }
        if (r != null && (r.statusCode() == 401 || r.statusCode() == 403) && REVOKED.contains(j.path("code").asText())) {
            clear();
            return need(j.path("error").asText("Phiên đăng nhập không còn hiệu lực. Đăng nhập lại."));
        }
        // không kết nối được / máy chủ lỗi: giấy phép ký số đã lưu
        long last = saved.path("checkedAt").asLong(0);
        if (System.currentTimeMillis() < last - CLOCK_SKEW) return need("Đồng hồ máy bị chỉnh lùi — kết nối mạng để kiểm tra lại tài khoản.");
        JsonNode l = verifiedLease(saved.path("lease"));
        if (l == null) return need("Không kết nối được máy chủ và giấy phép trên máy không hợp lệ. Kết nối mạng rồi đăng nhập.");
        if (System.currentTimeMillis() > l.path("exp").asLong())
            return need("Đã quá thời gian dùng khi mất mạng. Kết nối mạng để kiểm tra lại tài khoản.");
        Status s = fromLease(State.OFFLINE_OK, saved.path("lease"), "");
        return new Status(State.OFFLINE_OK, "Đang dùng khi mất mạng — cần kết nối lại trước " + new java.util.Date(s.expiresAt()) + ".",
                s.username(), s.displayName(), s.role(), s.apps(), s.expiresAt());
    }

    public synchronized void logout() {
        JsonNode saved = read();
        clear(); // xóa trước: máy chủ treo hoặc app tắt giữa chừng thì phiên trên máy cũng đã hết
        if (saved != null) try {
            post("/api/client/logout", JSON.createObjectNode().put("token", saved.path("token").asText()));
        } catch (Exception ignored) {
        }
    }

    /** Giấy phép đã hết hạn chưa, theo giờ máy chủ (header Date) để đồng hồ máy chạy sai không khóa nhầm; thiếu Date thì theo giờ máy. */
    static boolean expired(long exp, String serverDate, long localNow) {
        long now = localNow;
        try {
            now = ZonedDateTime.parse(serverDate, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();
        } catch (Exception ignored) {
        }
        return exp <= now;
    }

    /** Giấy phép trong câu trả lời: chữ ký đúng, đúng máy, đúng app và còn hạn; không thì coi như chưa nhận được câu trả lời. */
    private boolean freshLease(HttpResponse<String> r, JsonNode j) {
        JsonNode l = verifiedLease(j.path("lease"));
        return l != null && !expired(l.path("exp").asLong(), r.headers().firstValue("Date").orElse(null), System.currentTimeMillis());
    }

    /** payload của giấy phép nếu chữ ký đúng, đúng máy, đúng app; không thì null */
    JsonNode verifiedLease(JsonNode lease) {
        try {
            String payload = lease.path("payload").asText();
            Signature v = Signature.getInstance("Ed25519");
            v.initVerify(leaseKey);
            v.update(payload.getBytes(StandardCharsets.US_ASCII));
            if (!v.verify(Base64.getDecoder().decode(lease.path("sig").asText()))) return null;
            JsonNode p = JSON.readTree(Base64.getUrlDecoder().decode(payload));
            return machineId().equals(p.path("mid").asText()) && app.equals(p.path("app").asText()) ? p : null;
        } catch (Exception e) {
            return null;
        }
    }

    private Status fromLease(State st, JsonNode lease, String msg) {
        JsonNode p = verifiedLease(lease);
        if (p == null) return need("Giấy phép máy chủ gửi không hợp lệ (sai khóa công khai?).");
        List<String> apps = new ArrayList<>();
        p.path("apps").forEach(a -> apps.add(a.asText()));
        return new Status(st, msg, p.path("user").asText(), p.path("name").asText(), p.path("role").asText(), apps, p.path("exp").asLong());
    }

    private static Status need(String msg) { return new Status(State.NEED_LOGIN, msg, "", "", "", List.of(), 0); }

    private HttpResponse<String> post(String path, JsonNode body) throws Exception {
        HttpRequest rq = HttpRequest.newBuilder(URI.create(server + path)).timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json").header("User-Agent", "AppManagerClient/" + app)
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();
        return http.send(rq, HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode parse(String s) {
        try {
            JsonNode n = JSON.readTree(s);
            return n != null && n.isObject() ? n : JSON.createObjectNode();
        } catch (Exception e) {
            return JSON.createObjectNode();
        }
    }

    private JsonNode read() {
        try { return Files.isRegularFile(store) ? JSON.readTree(store.toFile()) : null; } catch (Exception e) { return null; }
    }

    private void write(JsonNode n) {
        try {
            Files.createDirectories(store.getParent());
            Path tmp = store.resolveSibling(store.getFileName() + ".tmp");
            Files.writeString(tmp, JSON.writeValueAsString(n), StandardCharsets.UTF_8);
            Files.move(tmp, store, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            throw new IllegalStateException("Không lưu được phiên đăng nhập vào máy (ổ đĩa đầy hoặc bị chặn ghi).");
        }
    }

    private void clear() {
        try { Files.deleteIfExists(store); } catch (Exception ignored) { }
    }
}
