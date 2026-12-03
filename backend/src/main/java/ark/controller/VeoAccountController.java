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

    /** {path}: file accounts.json của Vidora hoặc thư mục Vidora Studio. */
    @PostMapping("/import-vidora")
    public Map<String, Object> importVidora(@RequestBody Map<String, String> body) throws Exception {
        return service.importVidora(body.get("path"));
    }
}
