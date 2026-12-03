package ark.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ark.dto.VeoAccountDto;
import ark.dto.VeoAccountRequest;
import ark.service.veo.FlowSessionService;
import ark.service.veo.VeoLoginService;
import ark.service.veo.VeoAccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Tài khoản Google Flow do Studio Tool quản lý (thay cho tài khoản trong engine Vidora). */
@RestController
@RequestMapping("/api/v1/veo-accounts")
@RequiredArgsConstructor
public class VeoAccountController {
    private final VeoAccountService service;
    private final FlowSessionService sessions;
    private final VeoLoginService login;

    @GetMapping
    public List<VeoAccountDto> list() {
        return service.list();
    }

    @PostMapping
    public ResponseEntity<VeoAccountDto> create(@Valid @RequestBody VeoAccountRequest req) throws Exception {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(req));
    }

    @PutMapping("/{id}")
    public VeoAccountDto update(@PathVariable Long id, @Valid @RequestBody VeoAccountRequest req) throws Exception {
        VeoAccountDto d = service.update(id, req);
        sessions.forget(id); // cookie / loại có thể vừa đổi
        return d;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) throws Exception {
        service.delete(id);
        sessions.forget(id);
        return ResponseEntity.noContent().build();
    }

    /** Kiểm tra đăng nhập + credit của một tài khoản trên Google Flow. */
    @PostMapping("/{id}/check")
    public VeoAccountDto check(@PathVariable Long id) {
        return sessions.check(id);
    }

    /** Kiểm tra lần lượt mọi tài khoản đang bật có cookie. */
    @PostMapping("/check-all")
    public List<VeoAccountDto> checkAll() {
        for (VeoAccountDto a : service.list()) if (!a.disabled() && a.cookieSet()) sessions.check(a.id());
        return service.list();
    }

    /** Mở Chrome đăng nhập Google cho tài khoản; đăng nhập xong app tự lấy cookie và kiểm tra. */
    @PostMapping("/{id}/login")
    public Map<String, Object> login(@PathVariable Long id) {
        return login.start(id);
    }

    @GetMapping("/{id}/login")
    public Map<String, Object> loginStatus(@PathVariable Long id) {
        return login.status(id);
    }

    @DeleteMapping("/{id}/login")
    public Map<String, Object> loginCancel(@PathVariable Long id) {
        login.cancel(id);
        return login.status(id);
    }

    /** {path}: file accounts.json của Vidora hoặc thư mục Vidora Studio. */
    @PostMapping("/import-vidora")
    public Map<String, Object> importVidora(@RequestBody Map<String, String> body) throws Exception {
        return service.importVidora(body.get("path"));
    }
}
