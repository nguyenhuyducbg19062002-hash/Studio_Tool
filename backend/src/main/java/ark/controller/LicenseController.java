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
        AccessGuard.Countdown c = guard.countdown();
        if (c != null) m.put("countdown", c); // đang đếm giờ dừng việc nền: bị thu quyền / đăng xuất / mất mạng
        return m;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> b) {
        return license.login(String.valueOf(b.getOrDefault("username", "")).trim(), String.valueOf(b.getOrDefault("password", "")));
    }

    /** đổi mật khẩu khi bị buộc đổi (đăng nhập bằng mật khẩu tạm) */
    @PostMapping("/change-password")
    public Map<String, Object> changePassword(@RequestBody Map<String, String> b) {
        return license.changePassword(String.valueOf(b.getOrDefault("username", "")).trim(),
                String.valueOf(b.getOrDefault("current", "")), String.valueOf(b.getOrDefault("next", "")));
    }

    @PostMapping("/logout")
    public Map<String, Object> logout() { return license.logout(); }
}
