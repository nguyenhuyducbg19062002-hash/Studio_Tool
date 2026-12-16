package ark.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ark.entity.VeoAccount;
import ark.repository.VeoAccountRepository;
import ark.service.veo.FlowCaptchaService;
import ark.service.veo.VeoAccountPool;
import ark.service.veo.VeoModels;
import lombok.RequiredArgsConstructor;

/** Veo (Google Flow) cho màn hình kịch bản: trạng thái, tài khoản chọn được, model. */
@RestController
@RequestMapping("/api/v1/veo")
@RequiredArgsConstructor
public class VeoController {
    private final VeoAccountRepository accounts;
    private final VeoAccountPool pool;
    private final FlowCaptchaService captcha;
    private final ark.service.veo.VeoSettings settings;
    private final ark.service.ModelCatalogService catalog;

    /** Tóm tắt: số tài khoản dùng được, Chrome captcha. running = có ít nhất một tài khoản dùng được. */
    @GetMapping("/status")
    public Map<String, Object> status() {
        List<VeoAccount> all = accounts.findAllByOrderByNameAsc();
        long usable = all.stream().filter(a -> !a.isDisabled() && a.getType() != VeoAccount.Type.FREE
                && a.getStatus() != VeoAccount.Status.EXPIRED && !pool.isBenched(a.getId())).count();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("running", usable > 0);
        m.put("state", usable > 0 ? usable + " tài khoản dùng được" : all.isEmpty() ? "Chưa có tài khoản" : "Không có tài khoản dùng được");
        m.put("accounts", all.size());
        m.put("usable", usable);
        m.put("captcha", captcha.status());
        m.put("videoThreadsPerAccount", settings.threadsPerAccount());
        m.put("imageThreadsPerAccount", settings.imageThreadsPerAccount());
        return m;
    }

    /** Tài khoản cho ô chọn trong Cấu hình chạy: {name, type: pro|ultra|free, status, running, benchedUntil}. */
    @GetMapping("/accounts")
    public List<Map<String, Object>> accounts() {
        Map<Long, Map<String, Object>> snap = pool.snapshot();
        List<Map<String, Object>> out = new ArrayList<>();
        for (VeoAccount a : accounts.findAllByOrderByNameAsc()) {
            if (a.isDisabled()) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("name", a.getName());
            m.put("type", a.getType().name().toLowerCase(Locale.ROOT));
            m.put("status", a.getStatus() == VeoAccount.Status.EXPIRED ? "expired" : a.getStatus().name().toLowerCase(Locale.ROOT));
            m.put("credits", a.getCredits());
            m.putAll(snap.getOrDefault(a.getId(), Map.of()));
            out.add(m);
        }
        return out;
    }

    /** "Dùng lại ngay" tài khoản đang bị loại tạm thời. */
    @PostMapping("/accounts/{id}/unbench")
    public List<Map<String, Object>> unbench(@PathVariable Long id) {
        pool.release(id, true);
        return accounts();
    }

    @GetMapping("/models")
    public List<VeoModels.VeoModel> models() {
        return VeoModels.MODELS;
    }

    /** Model ảnh Banana trên Flow (danh sách tự cập nhật từ GitHub – ModelCatalogService), model mặc định, nguồn danh sách. */
    @GetMapping("/image-models")
    public Map<String, Object> imageModels() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("models", ark.integration.flow.FlowImageRequests.models());
        m.put("default", ark.integration.flow.FlowImageRequests.defaultModel());
        m.put("catalog", catalog.status());
        return m;
    }

    /** Tải lại danh sách model trên GitHub ngay. */
    @PostMapping("/image-models/refresh")
    public Map<String, Object> refreshImageModels() {
        catalog.refresh();
        return imageModels();
    }
}
