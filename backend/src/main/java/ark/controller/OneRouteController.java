package ark.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ark.service.oneroute.OneRouteService;
import lombok.RequiredArgsConstructor;

/** REST 1Route: key video / key ảnh (chỉ trả dạng che), kiểm key video, danh sách model video Seedance. */
@RestController
@RequestMapping("/api/v1/settings/oneroute")
@RequiredArgsConstructor
public class OneRouteController {
    private final OneRouteService oneroute;

    @GetMapping
    public Map<String, Object> status(@RequestParam(defaultValue = "false") boolean check) {
        return oneroute.status(check);
    }

    /** Lưu {videoKey?, imageKey?} (trống = giữ key cũ) rồi kiểm key video. */
    @PutMapping
    public Map<String, Object> save(@RequestBody Map<String, String> body) throws Exception {
        oneroute.save(body.get("videoKey"), body.get("imageKey"));
        return oneroute.status(true);
    }

    @DeleteMapping
    public Map<String, Object> clear(@RequestParam(defaultValue = "false") boolean video, @RequestParam(defaultValue = "false") boolean image)
            throws Exception {
        oneroute.clear(video, image);
        return oneroute.status(false);
    }
}
