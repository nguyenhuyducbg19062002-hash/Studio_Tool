package ark.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import ark.integration.byteplus.Json;
import ark.integration.flow.FlowImageRequests;
import lombok.extern.slf4j.Slf4j;

/**
 * Danh sách model tự cập nhật: tải models/catalog.json trên GitHub (repo của app, nhánh main) lúc mở app và mỗi 6 giờ,
 * lưu một bản trên máy (dùng khi không có mạng). Google Flow thêm / bỏ model ảnh → chỉ cần sửa file đó trên GitHub,
 * mọi máy tự nhận, không phải phát hành bản mới. Tải lỗi / file hỏng → giữ danh sách đang có (có sẵn trong app).
 * <p>
 * Model ảnh / video của 888API và boyesir lấy thẳng từ bảng giá của họ (Api888Service, BoyesirService), không qua đây.
 */
@Slf4j
@Service
public class ModelCatalogService {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private final String url;
    private final Path cache;
    private volatile String source = "có sẵn trong app";
    private volatile String updated;
    private volatile Instant checkedAt;
    private volatile String lastError;
    private final Api888Service api888;

    public ModelCatalogService(Api888Service api888,
            @Value("${app.models.url:https://raw.githubusercontent.com/${app.update.repo:nguyenhuyducbg19062002-hash/Studio_Tool}/main/models/catalog.json}") String url,
            @Value("${app.models.cache:#{systemProperties['user.home']}/.studio-tool/model-catalog.json}") String cache) {
        this.api888 = api888;
        this.url = url;
        this.cache = Path.of(cache);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            if (Files.isRegularFile(cache) && apply(Files.readString(cache, StandardCharsets.UTF_8))) source = "bản lưu trên máy";
        } catch (Exception e) {
            log.warn("Danh sách model: bản lưu trên máy hỏng – {}", e.getMessage());
        }
        Thread t = new Thread(() -> {
            refresh();
            api888.models(false); // nạp sẵn bảng giá 888API (model video + ảnh mới) cho ô chọn model
        }, "model-catalog");
        t.setDaemon(true);
        t.start();
    }

    @Scheduled(fixedDelay = 6 * 3600_000L, initialDelay = 6 * 3600_000L)
    public void scheduled() {
        refresh();
    }

    /** Tải bản mới trên GitHub; được thì lưu lại trên máy. */
    public synchronized Map<String, Object> refresh() {
        checkedAt = Instant.now();
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                    .header("Cache-Control", "no-cache").GET().build();
            HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
            if (!apply(r.body())) throw new IllegalStateException("file không có model hợp lệ");
            Files.createDirectories(cache.getParent());
            Files.writeString(cache, r.body(), StandardCharsets.UTF_8);
            source = "GitHub";
            lastError = null;
            log.info("Danh sách model: đã cập nhật từ GitHub (bản {}) – Flow ảnh: {}", updated,
                    FlowImageRequests.models().stream().map(FlowImageRequests.ImageModel::name).toList());
        } catch (Exception e) {
            lastError = e.getMessage();
            log.info("Danh sách model: không tải được bản mới ({}), dùng {}", e.getMessage(), source);
        }
        return status();
    }

    /** Áp file catalog. @return true = có ít nhất một phần hợp lệ. */
    boolean apply(String json) {
        Object root = Json.parse(json);
        boolean any = false;
        Object flow = Json.path(root, "flowImage");
        if (flow != null) {
            List<FlowImageRequests.ImageModel> list = new ArrayList<>();
            for (Object o : Json.list(flow, "models")) {
                String key = Json.str(o, "key");
                Object th = Json.path(o, "thinking");
                Object res = Json.path(o, "resolution");
                list.add(new FlowImageRequests.ImageModel(Json.str(o, "id"), name(o), key, Json.str(o, "note"),
                        th instanceof Boolean b ? b : "BELUGA".equals(key), Json.str(o, "until"), Json.str(o, "replacedBy"),
                        res instanceof Number n && n.intValue() > 0 ? n.intValue() : null));
            }
            any |= FlowImageRequests.apply(list, Json.str(flow, "default"));
        }
        if (any) updated = Json.str(root, "updated");
        return any;
    }

    private static String name(Object o) {
        String n = Json.str(o, "name");
        return n == null || n.isBlank() ? Json.str(o, "id") : n;
    }

    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("source", source);
        m.put("updated", updated);
        m.put("checkedAt", checkedAt == null ? null : checkedAt.toString());
        m.put("error", lastError);
        m.put("url", url);
        return m;
    }
}
