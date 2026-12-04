package ark.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ark.dto.JobDto;
import ark.service.BoyesirService;
import lombok.RequiredArgsConstructor;

/** Trang Tạo video – chế độ boyesir.com. */
@RestController
@RequestMapping("/api/v1/boyesir")
@RequiredArgsConstructor
public class BoyesirController {
    private final BoyesirService boyesir;

    /** {prompt, model, ratio, resolution, duration, generateAudio, count, refImages, refVideos, refAudios, firstFrame, lastFrame} → job. */
    @PostMapping("/videos")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public JobDto video(@RequestBody Map<String, Object> body) {
        return boyesir.video(body);
    }
}
