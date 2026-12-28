package ark.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ark.service.vipprompt.VippromptService;
import lombok.RequiredArgsConstructor;

/** REST Vipprompt / 狼帧: key (chỉ trả dạng che), kiểm key, danh mục model video (đọc từ vipprompt.cn). */
@RestController
@RequestMapping("/api/v1/settings/vipprompt")
@RequiredArgsConstructor
public class VippromptController {
    private final VippromptService vipprompt;

    @GetMapping
    public Map<String, Object> status(@RequestParam(defaultValue = "false") boolean check) {
        return vipprompt.status(check);
    }

    /** Lưu {key} (trống = giữ key cũ) rồi kiểm key. */
    @PutMapping
    public Map<String, Object> save(@RequestBody Map<String, String> body) throws Exception {
        vipprompt.save(body.get("key"));
        return vipprompt.status(true);
    }

    @DeleteMapping
    public Map<String, Object> clear() throws Exception {
        vipprompt.clear();
        return vipprompt.status(false);
    }
}
