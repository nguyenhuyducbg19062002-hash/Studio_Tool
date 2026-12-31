package ark.service;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Cổng đăng nhập App Manager cho Studio Tool (31/12/2026). Bắt người dùng đăng nhập bằng tài khoản admin cấp trên web quản lý;
 * mỗi máy một tài khoản (khóa theo mã phần cứng). Địa chỉ máy chủ + khóa công khai kiểm giấy phép nhúng sẵn ở đây.
 *
 * Giữ trạng thái đã kiểm gần nhất (không gọi mạng mỗi request): LicenseGateFilter chặn /api/** khi chưa có quyền dựa vào
 * allowedCached(); giao diện gọi /api/v1/license/status định kỳ để kiểm lại (admin khóa / gỡ máy / bỏ quyền có hiệu lực trong
 * vòng một nhịp). Không tạo luồng nền: kiểm chạy trong chính lượt gọi của giao diện.
 */
@Service
public class LicenseService {
    // Máy chủ quản lý (App-Manager trên Cloudflare) + khóa công khai Ed25519 kiểm giấy phép khi mất mạng.
    static final String SERVER = "https://gepa-studio.nguyenhuyducbg19062002-5b3.workers.dev";
    static final String PUBLIC_KEY = "MCowBQYDK2VwAyEAcYA6GpDjdnjutQ0gRGUhgJoVLh+iu6KQk8HwMokQvFA=";
    static final String APP = "studio";
    static final long RECHECK_MS = 30 * 60_000L;   // tự kiểm lại sau mỗi 30 phút khi giao diện hỏi trạng thái

    private final LicenseClient client;
    private volatile LicenseClient.Status last;
    private volatile long lastAt;

    public LicenseService() {
        String version;
        try {
            version = ark.desktop.AppVersion.version();
        } catch (Exception e) {
            version = "dev";
        }
        this.client = new LicenseClient(APP, SERVER, PUBLIC_KEY, version);
    }

    /** đã có quyền dùng app chưa, theo lần kiểm gần nhất — KHÔNG gọi mạng (dùng cho bộ lọc chặn /api) */
    public boolean allowedCached() {
        LicenseClient.Status s = last;
        return s != null && s.allowed();
    }

    /** Trạng thái cho giao diện. force = true (lúc mở app, hoặc bấm thử lại) hoặc đã quá hạn thì kiểm lại với máy chủ. */
    public synchronized Map<String, Object> status(boolean force) {
        if (force || last == null || System.currentTimeMillis() - lastAt > RECHECK_MS) {
            last = client.check();
            lastAt = System.currentTimeMillis();
        }
        return view(last);
    }

    public synchronized Map<String, Object> login(String username, String password) {
        try {
            last = client.login(username, password);
            lastAt = System.currentTimeMillis();
            return view(last);
        } catch (Exception e) {
            Map<String, Object> m = view(null);
            m.put("error", e.getMessage() == null ? "Đăng nhập lỗi." : e.getMessage());
            return m;
        }
    }

    /** Đổi mật khẩu khi đăng nhập bằng mật khẩu tạm (bị buộc đổi) — xong là vào app luôn. */
    public synchronized Map<String, Object> changePassword(String username, String current, String next) {
        try {
            last = client.changePassword(username, current, next);
            lastAt = System.currentTimeMillis();
            return view(last);
        } catch (Exception e) {
            Map<String, Object> m = view(null);
            m.put("error", e.getMessage() == null ? "Đổi mật khẩu lỗi." : e.getMessage());
            return m;
        }
    }

    public synchronized Map<String, Object> logout() {
        client.logout();
        last = new LicenseClient.Status(LicenseClient.State.NEED_LOGIN, "Đã đăng xuất.", "", "", "", List.of(), 0);
        lastAt = System.currentTimeMillis();
        return view(last);
    }

    public String machineId() {
        try { return client.machineId(); } catch (Exception e) { return ""; }
    }

    private Map<String, Object> view(LicenseClient.Status s) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        if (s == null) {
            m.put("state", "NEED_LOGIN"); m.put("allowed", false); m.put("message", "Chưa kiểm tra tài khoản.");
            m.put("server", SERVER); m.put("app", APP);
            return m;
        }
        m.put("state", s.state().name());
        m.put("allowed", s.allowed());
        m.put("mustChange", s.needChange());
        m.put("offline", s.state() == LicenseClient.State.OFFLINE_OK);
        m.put("message", s.message());
        m.put("username", s.username());
        m.put("displayName", s.displayName());
        m.put("role", s.role());
        m.put("apps", s.apps());
        m.put("expiresAt", s.expiresAt());
        m.put("server", SERVER);
        m.put("app", APP);
        return m;
    }
}
