package ark.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ark.dto.ImageGenerationRequest;
import ark.dto.JobDto;
import ark.dto.VideoGenerationRequest;
import ark.integration.byteplus.Models;
import ark.service.GenerationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Models + generation endpoints. Generation returns 202 with a job to poll at /api/v1/jobs/{id}. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class GenerationController {
    private final GenerationService generationService;
    private final ark.service.Api888Service api888;

    @GetMapping("/models")
    public Map<String, Object> models() {
        List<Map<String, String>> modes = new ArrayList<>();
        for (Models.VideoMode m : Models.VideoMode.values()) modes.add(Map.of("value", m.name(), "label", m.label));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("video", Models.VIDEO);
        m.put("image", Models.IMAGE);
        // ô "Tạo ảnh tham chiếu" của dự án kịch bản: Seedream (BytePlus) + model ảnh 888API (GPT Image, Gemini, Seedream 5.5)
        List<Object> scriptImage = new ArrayList<>(Models.IMAGE);
        // model ảnh 888API lấy từ bảng giá trực tiếp (có model mới là hiện); chờ tối đa 5 giây, mạng chậm thì dùng bản đang có
        try {
            java.util.concurrent.CompletableFuture.runAsync(() -> api888.models(false)).get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // dùng bản đang có
        }
        scriptImage.addAll(ark.service.Api888Service.imageModels());
        scriptImage.addAll(ark.service.oneroute.OneRouteService.IMAGE_MODELS); // model ảnh 1Route (key ảnh 1Route)
        // model ảnh Vipprompt đọc từ danh mục công khai vipprompt.cn (chờ tối đa 5 giây, mạng chậm thì dùng bản đang có)
        try {
            java.util.concurrent.CompletableFuture.runAsync(() -> ark.service.vipprompt.VippromptCatalog.load(false)).get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // dùng bản đang có
        }
        scriptImage.addAll(ark.service.vipprompt.VippromptCatalog.appImageModels());
        m.put("scriptImage", scriptImage);
        m.put("text", Models.TEXT);
        m.put("videoModes", modes);
        m.put("ratios", Models.RATIOS);
        return m;
    }

    @PostMapping("/images/generations")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public JobDto generateImage(@Valid @RequestBody ImageGenerationRequest request) throws Exception {
        return generationService.generateImage(request);
    }

    @PostMapping("/videos/generations")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public JobDto generateVideo(@Valid @RequestBody VideoGenerationRequest request) throws Exception {
        return generationService.generateVideo(request);
    }
}
