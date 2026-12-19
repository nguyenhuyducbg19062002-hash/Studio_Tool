package ark.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ark.dto.ConnectionTestDto;
import ark.dto.SettingsDto;
import ark.dto.SettingsUpdateRequest;
import ark.service.SettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/settings")
@RequiredArgsConstructor
public class SettingsController {
    private final SettingsService settingsService;
    private final ark.service.BotsdService botsd;
    private final ark.service.Api888Service api888;
    private final ark.service.BoyesirService boyesir;
    private final ark.service.MuseService muse;
    private final ark.config.Config config;

    @GetMapping
    public SettingsDto get() {
        return settingsService.get();
    }

    @PutMapping
    public SettingsDto update(@Valid @RequestBody SettingsUpdateRequest request) throws Exception {
        return settingsService.update(request);
    }

    @PostMapping("/connection-test")
    public ConnectionTestDto test() {
        return settingsService.testConnection();
    }

    /** Muse: trạng thái Chrome / đăng nhập, proxy, số clip chạy cùng lúc. */
    @GetMapping("/muse/status")
    public java.util.Map<String, Object> museStatus() throws Exception {
        return muse.status();
    }

    /** Muse: lưu {proxy, maxParallel}. Đổi proxy thì tắt Chrome Muse để lần sau mở lại qua proxy mới. */
    @PutMapping("/muse")
    public java.util.Map<String, Object> museSave(@RequestBody java.util.Map<String, Object> body) throws Exception {
        if (body.containsKey("proxy")) {
            String proxy = String.valueOf(body.get("proxy") == null ? "" : body.get("proxy")).trim().replaceFirst("^https?://", "");
            if (!proxy.isEmpty() && !proxy.matches("[A-Za-z0-9_.-]+:[0-9]{2,5}")) throw new IllegalArgumentException("Proxy phải dạng host:cổng, vd 127.0.0.1:8080");
            if (!proxy.equals(config.museProxy())) muse.closeBrowser();
            config.setMuseProxy(proxy);
        }
        if (body.get("maxParallel") instanceof Number n) config.setMuseMaxParallel(n.intValue());
        config.save();
        return muse.status();
    }

    /** Muse: mở Chrome Muse để người dùng đăng nhập muse.ai. */
    @PostMapping("/muse/open")
    public java.util.Map<String, Object> museOpen() throws Exception {
        return muse.openForLogin();
    }

    /** Đăng nhập BOTSD {username, password} (để trống = dùng tài khoản đã lưu); trả về số dư + bảng giá. */
    @PostMapping("/botsd/login")
    public java.util.Map<String, Object> botsdLogin(@RequestBody(required = false) java.util.Map<String, String> body) throws Exception {
        String u = body == null ? null : body.get("username");
        String p = body == null ? null : body.get("password");
        botsd.login(u, p);
        return botsd.status();
    }

    /** Số dư Point + bảng giá BOTSD hiện hành. */
    @GetMapping("/botsd/status")
    public java.util.Map<String, Object> botsdStatus() throws Exception {
        return botsd.status();
    }

    /** Lưu 888API {key?, imageHost?} (key để trống / còn dạng che = giữ key cũ); trả về số dư nếu đã có key. */
    @PutMapping("/api888")
    public java.util.Map<String, Object> api888Save(@RequestBody java.util.Map<String, String> body) throws Exception {
        api888.save(body.get("key"), body.get("imageHost"));
        return api888.configured() ? api888.status() : java.util.Map.of();
    }

    /** Số dư + model 888API key nhìn thấy. */
    @GetMapping("/api888/status")
    public java.util.Map<String, Object> api888Status() throws Exception {
        return api888.status();
    }

    /** Xoá API key 888API trên máy này. */
    @DeleteMapping("/api888")
    public org.springframework.http.ResponseEntity<Void> api888Clear() throws Exception {
        api888.clear();
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    /** Danh sách model 888API app biết (giới hạn thời lượng / tỉ lệ / số ảnh). */
    /** Nơi để ảnh của 888API dùng được không (TOS: thử bucket thật). */
    @GetMapping("/api888/image-host-check")
    public java.util.Map<String, Object> api888ImageHostCheck(@org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean force) {
        return api888.checkImageHost(force);
    }

    @GetMapping("/api888/models")
    public java.util.List<ark.service.Api888Service.Model> api888Models(
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean fresh) {
        return api888.models(fresh); // bảng giá trực tiếp 888API (không cần key), lưu tạm 10 phút
    }

    /** Lưu API key boyesir {key} (để trống / còn dạng che = giữ key cũ); trả về kết quả kiểm tra key. */
    @PutMapping("/boyesir")
    public java.util.Map<String, Object> boyesirSave(@RequestBody java.util.Map<String, String> body) throws Exception {
        boyesir.save(body.get("key"));
        return boyesir.configured() ? boyesir.status() : java.util.Map.of();
    }

    @GetMapping("/boyesir/status")
    public java.util.Map<String, Object> boyesirStatus() throws Exception {
        return boyesir.status();
    }

    @DeleteMapping("/boyesir")
    public org.springframework.http.ResponseEntity<Void> boyesirClear() throws Exception {
        boyesir.clear();
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    /** Model video + giá của boyesir (bảng giá trực tiếp, không cần key). */
    @GetMapping("/boyesir/models")
    public java.util.List<ark.service.BoyesirService.Model> boyesirModels(
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean fresh) throws Exception {
        return boyesir.models(fresh);
    }

    /** Đăng xuất BOTSD: xoá token và mật khẩu đã lưu (giữ tên đăng nhập). */

    @DeleteMapping("/botsd")
    public org.springframework.http.ResponseEntity<Void> botsdLogout() throws Exception {
        botsd.logout();
        return org.springframework.http.ResponseEntity.noContent().build();
    }
}
