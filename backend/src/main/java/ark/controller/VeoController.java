package ark.controller;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ark.config.Config;
import ark.service.veo.VeoEngineService;
import ark.service.veo.VeoModels;
import lombok.RequiredArgsConstructor;

/** Engine Veo (Vidora): trạng thái, bật / tắt, cấu hình, tài khoản Google Flow, model. */
@RestController
@RequestMapping("/api/v1/veo")
@RequiredArgsConstructor
public class VeoController {
    private final VeoEngineService engine;
    private final Config config;

    @GetMapping("/status")
    public Map<String, Object> status() {
        return engine.status();
    }

    /** Bật engine ở nền (lần đầu có thể mất vài phút để cài thư viện) – giao diện hỏi lại /status. */
    @PostMapping("/start")
    public Map<String, Object> start() {
        engine.startAsync();
        return engine.status();
    }

    @PostMapping("/stop")
    public Map<String, Object> stop() {
        engine.stop();
        return engine.status();
    }

    /** Lưu {port?, engineDir?, nodePath?, autoStart?}. Đổi cổng / thư mục thì tắt engine đang chạy để lần sau bật lại theo cấu hình mới. */
    @PutMapping("/settings")
    public Map<String, Object> save(@RequestBody Map<String, Object> body) throws Exception {
        boolean restart = false;
        if (body.get("port") != null) {
            int port = Integer.parseInt(String.valueOf(body.get("port")).trim());
            if (port < 1024 || port > 65535) throw new IllegalArgumentException("Cổng engine Veo phải từ 1024 đến 65535");
            if (port == 8090 || port == 18090) throw new IllegalArgumentException("Cổng " + port + " là cổng của Studio Tool – chọn cổng khác");
            restart |= port != config.veoPort();
            config.setVeoPort(port);
        }
        if (body.get("engineDir") != null) {
            String d = String.valueOf(body.get("engineDir")).trim();
            if (!d.isEmpty() && !java.nio.file.Files.isRegularFile(java.nio.file.Path.of(d, "server.js"))) {
                throw new IllegalArgumentException("Thư mục " + d + " không có server.js của engine Veo");
            }
            restart |= !d.equals(config.veoEngineDir());
            config.setVeoEngineDir(d);
        }
        if (body.get("nodePath") != null) config.setNodePath(String.valueOf(body.get("nodePath")));
        if (body.get("autoStart") != null) config.setVeoAutoStart(Boolean.valueOf(String.valueOf(body.get("autoStart"))));
        config.save();
        if (restart) engine.stop();
        return engine.status();
    }

    @GetMapping("/accounts")
    public List<Map<String, Object>> accounts() {
        return engine.accounts();
    }

    @GetMapping("/models")
    public List<VeoModels.VeoModel> models() {
        return VeoModels.MODELS;
    }
}
