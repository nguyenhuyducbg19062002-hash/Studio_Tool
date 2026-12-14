package ark.controller;

import java.io.IOException;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ark.service.UpdateService;
import lombok.RequiredArgsConstructor;

/** Tự cập nhật qua GitHub Releases: xem trạng thái / kiểm tra / tải về / cài. */
@RestController
@RequestMapping("/api/v1/app/update")
@RequiredArgsConstructor
public class UpdateController {
    private final UpdateService updates;

    /** check=true: hỏi lại GitHub ngay (nút "Kiểm tra cập nhật"); mặc định trả kết quả lần kiểm tra gần nhất. */
    @GetMapping
    public ResponseEntity<?> status(@RequestParam(defaultValue = "false") boolean check) {
        if (!check) return ResponseEntity.ok(updates.status());
        try {
            return ResponseEntity.ok(updates.check());
        } catch (IOException e) {
            return error("Không kiểm tra được bản mới: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return error("Bị huỷ");
        }
    }

    @PostMapping("/download")
    public ResponseEntity<?> download() {
        try {
            return ResponseEntity.ok(updates.download());
        } catch (IllegalStateException e) {
            return error(e.getMessage());
        }
    }

    @PostMapping("/install")
    public ResponseEntity<?> install() {
        try {
            return ResponseEntity.ok(updates.install());
        } catch (IllegalStateException | IOException e) {
            return error(e.getMessage());
        }
    }

    private static ResponseEntity<?> error(String msg) {
        return ResponseEntity.badRequest().body(java.util.Map.of("code", "UPDATE", "error", msg));
    }
}
