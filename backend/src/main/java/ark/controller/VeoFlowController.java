package ark.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ark.service.veo.FlowCaptchaService;
import ark.service.veo.VeoSettings;
import lombok.RequiredArgsConstructor;

/** Veo chạy trong Java: cài đặt, Chrome captcha. */
@RestController
@RequestMapping("/api/v1/veo-flow")
@RequiredArgsConstructor
public class VeoFlowController {
    private final VeoSettings settings;
    private final FlowCaptchaService captcha;
    private final ark.service.veo.FlowGenerationService generation;

    @GetMapping("/settings")
    public Map<String, Object> settings() {
        return settings.view();
    }

    @PutMapping("/settings")
    public Map<String, Object> save(@RequestBody Map<String, Object> body) throws Exception {
        return settings.save(body);
    }

    /** Trang Tạo ảnh – chế độ Google Flow (Banana): {prompt, model, ratio, count, refs} → job. */
    @PostMapping("/images")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
    public ark.dto.JobDto image(@RequestBody Map<String, Object> body) {
        return generation.image(body);
    }

    /** Trang Tạo video – chế độ Veo (Google Flow): {prompt, model, ratio, duration, refImages} → job. */
    @PostMapping("/videos")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
    public ark.dto.JobDto video(@RequestBody Map<String, Object> body) {
        return generation.video(body);
    }

    @GetMapping("/captcha")
    public List<Map<String, Object>> captchaStatus() {
        return captcha.status();
    }

    /** Lấy thử một token captcha (mở Chrome nếu chưa mở). Không trả token, chỉ độ dài + thời gian. */
    @PostMapping("/captcha/test")
    public Map<String, Object> captchaTest() throws Exception {
        long t0 = System.currentTimeMillis();
        String token = captcha.token(FlowCaptchaService.ACTION_VIDEO);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", true);
        m.put("tokenLength", token.length());
        m.put("ms", System.currentTimeMillis() - t0);
        m.put("browsers", captcha.status());
        return m;
    }

    @PostMapping("/captcha/show")
    public List<Map<String, Object>> captchaShow() {
        captcha.showAll();
        return captcha.status();
    }

    @PostMapping("/captcha/hide")
    public List<Map<String, Object>> captchaHide() {
        captcha.hideAll();
        return captcha.status();
    }

    @PostMapping("/captcha/restart")
    public List<Map<String, Object>> captchaRestart() {
        captcha.restartAll();
        return captcha.status();
    }

    @PostMapping("/captcha/close")
    public List<Map<String, Object>> captchaClose() {
        captcha.closeAll();
        return captcha.status();
    }
}
