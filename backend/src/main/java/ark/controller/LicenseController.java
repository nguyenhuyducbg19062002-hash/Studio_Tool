package ark.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import ark.service.LicenseService;
import ark.service.access.AccessGuard;

/** Đăng nhập App Manager: giao diện gọi để hiện màn đăng nhập và kiểm quyền. Luôn mở (LicenseGateFilter không chặn /api/v1/license/*). */
@RestController
@RequestMapping("/api/v1/license")
public class LicenseController {
    private final LicenseService license;
    private final AccessGuard guard;

    public LicenseController(LicenseService license, AccessGuard guard) {
        this.license = license;
        this.guard = guard;
    }

    /** trạng thái quyền; ?force=1 để kiểm lại ngay với máy chủ (lúc mở app) */
    @GetMapping("/status")
    public Map<String, Object> status(@RequestParam(defaultValue = "false") boolean force) {
        Map<String, Object> m = license.status(force);
        if (guard.closing()) return closing(m);
        AccessGuard.Countdown c = guard.countdown();
        if (c != null) m.put("countdown", c); // đang đếm giờ dừng việc nền: bị thu quyền / đăng xuất / mất mạng
        return m;
    }

    private static Map<String, Object> closing(Map<String, Object> m) {
        String text = "App đang lưu và tắt. Mở lại sau ít giây rồi đăng nhập.";
        m.put("allowed", false);
        m.put("closing", true);
        m.put("message", text);
        m.put("error", text);
        return m;
    }

    /** Lý do app tự tắt lần trước, chỉ trả về một lần. */
    @GetMapping("/last-close")
    public Map<String, Object> lastClose() {
        String s = ark.service.access.LastClose.take();
        return s == null ? Map.of() : Map.of("reason", s);
    }

    /** Số việc nền đang chạy, để hỏi lại trước khi đăng xuất. */
    @GetMapping("/active-work")
    public Map<String, Object> activeWork() {
        return Map.of("count", guard.activeWork());
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> b) {
        if (guard.closing()) return closing(new java.util.HashMap<>());
        Map<String, Object> m = license.login(String.valueOf(b.getOrDefault("username", "")).trim(), String.valueOf(b.getOrDefault("password", "")));
        return guard.closing() ? closing(m) : m; // hết giờ đúng lúc đang đăng nhập
    }

    /** đổi mật khẩu khi bị buộc đổi (đăng nhập bằng mật khẩu tạm) */
    @PostMapping("/change-password")
    public Map<String, Object> changePassword(@RequestBody Map<String, String> b) {
        if (guard.closing()) return closing(new java.util.HashMap<>());
        Map<String, Object> m = license.changePassword(String.valueOf(b.getOrDefault("username", "")).trim(),
                String.valueOf(b.getOrDefault("current", "")), String.valueOf(b.getOrDefault("next", "")));
        return guard.closing() ? closing(m) : m;
    }

    @PostMapping("/logout")
    public Map<String, Object> logout() { return license.logout(); }
}
