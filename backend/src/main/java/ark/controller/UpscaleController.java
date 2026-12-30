package ark.controller;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ark.service.upscale.Upscale4kService;
import lombok.RequiredArgsConstructor;

/** REST nâng 4K (Video2X / SeedVR2) cho clip kịch bản: cài đặt + trạng thái hàng đợi, xếp hàng / huỷ, phát file 4K. */
@RestController
@RequestMapping("/api/v1/upscale")
@RequiredArgsConstructor
public class UpscaleController {
    private final Upscale4kService upscale;

    @GetMapping
    public Map<String, Object> status() {
        return upscale.status();
    }

    /** {enabled?, engine?, video2x?, seedvr2?, ffmpeg?, ffprobe?, shortSide?} – chỉ đổi khoá có gửi. */
    @PutMapping
    public Map<String, Object> save(@RequestBody Map<String, Object> body) throws Exception {
        upscale.save(body);
        return upscale.status();
    }

    /** Tự tải Video2X + ffmpeg về .studio-tool/tools (chạy nền, xem tiến độ ở trường installing). */
    @PostMapping("/install")
    public Map<String, Object> install() {
        upscale.install();
        return upscale.status();
    }

    /** Xếp hàng các clip {clipIds:[…]}; again=true nâng lại cả clip đã có 4K. */
    @PostMapping("/clips")
    public Map<String, Object> queue(@RequestBody Map<String, List<Long>> body, @RequestParam(defaultValue = "false") boolean again) {
        return Map.of("queued", upscale.queue(body.getOrDefault("clipIds", List.of()), again));
    }

    /** Xếp hàng mọi clip đã xong của dự án. */
    @PostMapping("/projects/{id}")
    public Map<String, Object> queueProject(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean again) {
        return Map.of("queued", upscale.queueProject(id, again));
    }

    @DeleteMapping("/clips/{id}")
    public Map<String, Object> cancel(@PathVariable Long id) {
        upscale.cancel(id);
        return Map.of("ok", true);
    }

    @GetMapping("/clips/{id}/video")
    public ResponseEntity<Resource> video(@PathVariable Long id) {
        Path p = upscale.fileOf(id);
        if (p == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("video/mp4")).body(new FileSystemResource(p));
    }
}
