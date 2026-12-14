package ark.controller;

import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ark.desktop.DesktopShell;
import lombok.RequiredArgsConstructor;

/** Thông tin app + heartbeat của cửa sổ (bản desktop dùng để biết cửa sổ còn mở không). */
@RestController
@RequestMapping("/api/v1/app")
@RequiredArgsConstructor
public class AppController {
    private final ObjectProvider<DesktopShell> shell;

    @GetMapping("/ping")
    public Map<String, Object> ping() {
        // version / build: bản desktop mới mở lên so mã build để biết Ark Studio đang chạy có phải chính nó không
        return Map.of("app", "studio-tool", "desktop", shell.getIfAvailable() != null,
                "version", ark.desktop.AppVersion.version(), "build", ark.desktop.AppVersion.build());
    }

    @PostMapping("/heartbeat")
    public ResponseEntity<Void> heartbeat() {
        shell.ifAvailable(DesktopShell::heartbeat);
        return ResponseEntity.noContent().build();
    }

    /** Setup.exe bản mới gọi để tắt app đang chạy trước khi cập nhật (backend chỉ nghe 127.0.0.1). */
    @PostMapping("/quit")
    public ResponseEntity<Void> quit(
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Studio-Installer", required = false) String installer) {
        // header riêng → trang web lạ không gửi được (bị chặn ở bước CORS preflight), chỉ trình cài / script gọi được
        if (!"1".equals(installer)) return ResponseEntity.status(403).build();
        shell.ifAvailable(DesktopShell::quitForUpdate);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/closing")
    public ResponseEntity<Void> closing() {
        shell.ifAvailable(DesktopShell::closing);
        return ResponseEntity.noContent().build();
    }
}
