package ark.service;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Cổng đăng nhập App Manager cho Studio Tool (31/12/2026). Bắt người dùng đăng nhập bằng tài khoản admin cấp trên web quản lý;
 * mỗi máy một tài khoản (khóa theo mã phần cứng). Địa chỉ máy chủ + khóa công khai kiểm giấy phép nhúng sẵn ở đây.
 *
 * Giữ trạng thái đã kiểm gần nhất (không gọi mạng mỗi request): LicenseGateFilter chặn /api/** khi chưa có quyền dựa vào
 * allowedCached(); {@link ark.service.access.AccessGuard} gọi recheck() bằng luồng nền nên admin khóa / gỡ máy / bỏ quyền có hiệu
 * lực trong vài phút dù giao diện không hỏi.
 */
@Service
public class LicenseService {
    // Máy chủ quản lý (App-Manager trên Cloudflare) + khóa công khai Ed25519 kiểm giấy phép khi mất mạng.
    static final String SERVER = "https://gepa-studio.nguyenhuyducbg19062002-5b3.workers.dev";
    static final String PUBLIC_KEY = "MCowBQYDK2VwAyEAcYA6GpDjdnjutQ0gRGUhgJoVLh+iu6KQk8HwMokQvFA=";
    static final String APP = "studio";
    /** Máy chủ vừa xác nhận trong khoảng này thì tin máy chủ, kể cả khi đồng hồ máy chạy sai làm giấy phép trông như hết hạn. */
    static final long FRESH_MS = 30 * 60_000L;

    private final LicenseClient client;
    private volatile LicenseClient.Status last;
    private volatile long lastAt;

    private volatile boolean loggedOut;

    public LicenseService() {
        this(new LicenseClient(APP, SERVER, PUBLIC_KEY, version()));
    }

    LicenseService(LicenseClient client) {
        this.client = client;
    }

    private static String version() {
        try {
            return ark.desktop.AppVersion.version();
        } catch (Exception e) {
            return "dev";
        }
    }

    /** Đang có quyền dùng app không, theo lần kiểm gần nhất và hạn giấy phép — KHÔNG gọi mạng (dùng cho bộ lọc chặn /api). */
    public boolean allowedCached() {
        LicenseClient.Status s = last;
        if (s == null || !s.allowed()) return false;
        long now = System.currentTimeMillis();
        boolean fresh = s.state() == LicenseClient.State.OK && Math.abs(now - lastAt) < FRESH_MS;
        return fresh || now <= s.expiresAt();
    }

    /** Người dùng tự bấm Đăng xuất (khác với bị thu quyền). */
    public boolean loggedOut() {
        return loggedOut;
    }

    /** Lời báo của lần kiểm gần nhất. */
    public String message() {
        LicenseClient.Status s = last;
        if (s == null) return "Chưa kiểm tra tài khoản.";
        return s.allowed() && !allowedCached() ? "Giấy phép đã hết hạn. Kết nối mạng để kiểm tra lại tài khoản." : s.message();
    }

    public String server() {
        return client.server();
    }

    /** Hỏi lại máy chủ quản lý (luồng nền gọi định kỳ). Không còn phiên thì giữ nguyên trạng thái, để không mất lý do bị từ chối. */
    public synchronized void recheck() {
        if (last != null && !client.hasSession()) return;
        LicenseClient.Status s = client.check();
        lastAt = System.currentTimeMillis();
        last = s;
    }

    /** Trạng thái cho giao diện. force = true (lúc mở app, hoặc bấm thử lại) thì kiểm lại với máy chủ. */
    public Map<String, Object> status(boolean force) {
        if (force || last == null) recheck();
        return view(last);
    }

    public Map<String, Object> login(String username, String password) {
        return signIn(() -> client.login(username, password), "Đăng nhập lỗi.");
    }

    /** Đổi mật khẩu khi đăng nhập bằng mật khẩu tạm (bị buộc đổi) — xong là vào app luôn. */
    public Map<String, Object> changePassword(String username, String current, String next) {
        return signIn(() -> client.changePassword(username, current, next), "Đổi mật khẩu lỗi.");
    }

    private synchronized Map<String, Object> signIn(java.util.concurrent.Callable<LicenseClient.Status> call, String failed) {
        try {
            LicenseClient.Status s = call.call();
            lastAt = System.currentTimeMillis();
            last = s;
            if (s.allowed()) loggedOut = false;
            return view(s);
        } catch (Exception e) {
            Map<String, Object> m = view(null);
            m.put("error", e.getMessage() == null ? failed : e.getMessage());
            return m;
        }
    }

    public synchronized Map<String, Object> logout() {
        loggedOut = true;
        last = new LicenseClient.Status(LicenseClient.State.NEED_LOGIN, "Đã đăng xuất.", "", "", "", List.of(), 0);
        client.logout();
        return view(last);
    }

    public String machineId() {
        try { return client.machineId(); } catch (Exception e) { return ""; }
    }

    private Map<String, Object> view(LicenseClient.Status s) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        if (s == null) {
            m.put("state", "NEED_LOGIN"); m.put("allowed", false); m.put("message", "Chưa kiểm tra tài khoản.");
            m.put("server", client.server()); m.put("app", APP);
            return m;
        }
        m.put("state", s.state().name());
        m.put("allowed", s == last ? allowedCached() : s.allowed());
        m.put("mustChange", s.needChange());
        m.put("offline", s.state() == LicenseClient.State.OFFLINE_OK);
        m.put("message", s == last ? message() : s.message());
        m.put("username", s.username());
        m.put("displayName", s.displayName());
        m.put("role", s.role());
        m.put("apps", s.apps());
        m.put("expiresAt", s.expiresAt());
        m.put("server", client.server());
        m.put("app", APP);
        return m;
    }
}
