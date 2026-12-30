package ark.service.upscale;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.entity.ClipUpscale;
import ark.entity.ScriptClip;
import ark.repository.ClipUpscaleRepository;
import ark.repository.ScriptClipRepository;
import ark.service.FileLibraryService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Hàng đợi nâng 4K cho kịch bản hàng loạt (30/12/2026). Card đồ hoạ chỉ có một → nâng LẦN LƯỢT từng clip, không song song.
 * <p>
 * Không móc vào từng nguồn video (BytePlus, 888API, Muse, Vipprompt…): cứ 4 giây xem có clip nào đã SUCCEEDED (có file video)
 * mà file đó chưa được nâng. Thứ tự: clip xếp hàng bằng tay trước, rồi clip tự động (xong sau lúc bật "Tự nâng 4K").
 * File 4K nằm cạnh video gốc trong thư mục con {@code 4K/}, cùng tên – video gốc giữ nguyên (thư mục Videos quét không đệ quy
 * nên bản 4K không bị nhận nhầm là video của cảnh).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Upscale4kService {
    private final Config config;
    private final ClipUpscaleRepository rows;
    private final ScriptClipRepository clips;
    private final FileLibraryService fileLibrary;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "upscale-4k");
        t.setDaemon(true);
        return t;
    });
    private volatile Long runningClip;
    private volatile String runningLog;
    private volatile boolean cancelRunning;
    /** Báo "chưa cài tool" một lần thôi, không lặp mỗi 4 giây. */
    private volatile String lastNotReady;

    @PostConstruct
    void recover() {
        // app tắt giữa chừng → clip đang nâng quay lại hàng đợi
        for (ClipUpscale u : rows.findByStatusOrderByQueuedAtAsc(ClipUpscale.Status.RUNNING)) {
            u.setStatus(ClipUpscale.Status.QUEUED);
            u.setError(null);
            rows.save(u);
        }
    }

    @PreDestroy
    void stop() {
        cancelRunning = true;
        worker.shutdownNow();
    }

    public UpscaleSettings settings() {
        return UpscaleSettings.read(config);
    }

    /** Lưu cài đặt; bật "tự nâng" lần mới thì mốc = bây giờ (clip đã xong từ trước không bị nâng hàng loạt). */
    public synchronized UpscaleSettings save(Map<String, Object> body) throws java.io.IOException {
        UpscaleSettings old = settings();
        if (body.containsKey("enabled")) {
            boolean on = Boolean.parseBoolean(String.valueOf(body.get("enabled")));
            if (on && !old.enabled()) config.setString("upscale_since", Instant.now().toString());
            config.setString("upscale_enabled", String.valueOf(on));
        }
        if (body.get("engine") != null) config.setString("upscale_engine", UpscaleSettings.engineOf(String.valueOf(body.get("engine"))).name());
        for (String k : List.of("video2x", "seedvr2", "ffmpeg", "ffprobe")) {
            if (body.containsKey(k)) config.setString("upscale_" + k, body.get(k) == null ? "" : String.valueOf(body.get(k)).trim().replace("\"", ""));
        }
        if (body.get("shortSide") != null) config.setString("upscale_short_side", String.valueOf(body.get("shortSide")));
        config.save();
        lastNotReady = null;
        return settings();
    }

    public Map<String, Object> status() {
        UpscaleSettings s = settings();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enabled", s.enabled());
        m.put("engine", s.engine());
        m.put("since", s.since());
        m.put("video2x", s.video2xExe());
        m.put("seedvr2", s.seedvr2Dir());
        m.put("ffmpeg", s.ffmpeg());
        m.put("ffprobe", s.ffprobe());
        m.put("shortSide", s.shortSide());
        m.put("video2xInstalled", s.video2xInstalled());
        m.put("seedvr2Installed", s.seedvr2Installed());
        m.put("notReady", s.notReady());
        Long r = runningClip;
        m.put("runningClipId", r);
        m.put("runningCode", r == null ? null : clips.findById(r).map(ScriptClip::getCode).orElse(null));
        m.put("runningLog", runningLog);
        long manual = rows.countByStatus(ClipUpscale.Status.QUEUED);
        long auto = s.enabled() ? rows.autoCandidates(ScriptClip.Status.SUCCEEDED, s.since(), PageRequest.of(0, 500)).size() : 0;
        m.put("queued", manual + auto);
        m.put("done", rows.countByStatus(ClipUpscale.Status.DONE));
        m.put("failed", rows.countByStatus(ClipUpscale.Status.FAILED));
        return m;
    }

    /** Trạng thái 4K của các clip trên một trang bảng (để ghép vào ScriptClipDto). */
    public Map<Long, ClipUpscale> of(Collection<Long> clipIds) {
        if (clipIds.isEmpty()) return Map.of();
        return rows.findByClipIdIn(clipIds).stream().collect(Collectors.toMap(ClipUpscale::getClipId, Function.identity()));
    }

    public String logOf(Long clipId) {
        return clipId.equals(runningClip) ? runningLog : null;
    }

    /** Xếp hàng nâng 4K bằng tay (clip đã xong). {@code again} = nâng lại cả clip đã có bản 4K. @return số clip đã xếp. */
    public synchronized int queue(Collection<Long> clipIds, boolean again) {
        int n = 0;
        for (ScriptClip c : clips.findAllById(clipIds)) {
            if (c.getStatus() != ScriptClip.Status.SUCCEEDED || c.getFileId() == null || c.getId().equals(runningClip)) continue;
            ClipUpscale u = rows.findById(c.getId()).orElse(new ClipUpscale(c.getId(), c.getProjectId()));
            if (!again && u.getStatus() == ClipUpscale.Status.DONE && c.getFileId().equals(u.getSourceFileId())) continue;
            if (u.getStatus() == ClipUpscale.Status.QUEUED) continue;
            u.setStatus(ClipUpscale.Status.QUEUED);
            u.setSourceFileId(null);
            u.setError(null);
            u.setQueuedAt(Instant.now());
            rows.save(u);
            n++;
        }
        return n;
    }

    public int queueProject(Long projectId, boolean again) {
        return queue(clips.findByProjectIdOrderBySeq(projectId).stream().map(ScriptClip::getId).toList(), again);
    }

    /** Huỷ: clip đang nâng thì dừng tool; clip đang chờ thì bỏ khỏi hàng. */
    public synchronized void cancel(Long clipId) {
        if (clipId.equals(runningClip)) {
            cancelRunning = true;
            return;
        }
        rows.findById(clipId).ifPresent(u -> {
            if (u.getStatus() == ClipUpscale.Status.QUEUED) {
                u.setStatus(ClipUpscale.Status.FAILED);
                u.setError("Đã bỏ khỏi hàng đợi 4K");
                u.setFinishedAt(Instant.now());
                rows.save(u);
            }
        });
    }

    @Scheduled(fixedDelay = 4000, initialDelay = 15000)
    public void tick() {
        if (runningClip != null) return;
        try {
            UpscaleSettings s = settings();
            ScriptClip next = pickNext(s);
            if (next == null) return;
            String nr = s.notReady();
            if (nr != null) {
                // tự động: chờ người cài tool, không đánh lỗi hàng loạt clip; xếp tay: báo lỗi ngay để người thấy
                ClipUpscale u = rows.findById(next.getId()).orElse(null);
                if (u != null && u.getStatus() == ClipUpscale.Status.QUEUED) fail(u, nr);
                else if (!nr.equals(lastNotReady)) log.warn("Tự nâng 4K đang bật nhưng {}", nr);
                lastNotReady = nr;
                return;
            }
            Long id = next.getId();
            runningClip = id;
            cancelRunning = false;
            runningLog = "Chuẩn bị nâng 4K…";
            worker.submit(() -> process(id, s));
        } catch (Exception e) {
            runningClip = null;
            log.warn("Hàng đợi 4K: {}", e.toString());
        }
    }

    private ScriptClip pickNext(UpscaleSettings s) {
        for (ClipUpscale u : rows.findByStatusOrderByQueuedAtAsc(ClipUpscale.Status.QUEUED)) {
            ScriptClip c = clips.findById(u.getClipId()).orElse(null);
            if (c != null && c.getStatus() == ScriptClip.Status.SUCCEEDED && c.getFileId() != null) return c;
            if (c == null) rows.delete(u);
            else fail(u, "Clip chưa có video xong");
        }
        if (!s.enabled()) return null;
        List<ScriptClip> auto = rows.autoCandidates(ScriptClip.Status.SUCCEEDED, s.since(), PageRequest.of(0, 1));
        return auto.isEmpty() ? null : auto.get(0);
    }

    private void process(Long clipId, UpscaleSettings s) {
        ClipUpscale u = null;
        try {
            ScriptClip c = clips.findById(clipId).orElseThrow();
            u = rows.findById(clipId).orElse(new ClipUpscale(clipId, c.getProjectId()));
            u.setSourceFileId(c.getFileId());
            u.setStatus(ClipUpscale.Status.RUNNING);
            u.setEngine(s.engine());
            u.setError(null);
            u.setOutPath(null);
            if (u.getQueuedAt() == null) u.setQueuedAt(Instant.now());
            u.setStartedAt(Instant.now());
            u.setFinishedAt(null);
            u = rows.save(u);

            Path src = fileLibrary.pathOf(fileLibrary.get(c.getFileId()));
            if (!Files.isRegularFile(src)) throw new java.io.IOException("Không còn file video gốc: " + src);
            Path out = src.getParent().resolve("4K").resolve(UpscaleEngine.stem(src) + ".mp4");
            log.info("Nâng 4K clip {} ({}) → {}", c.getCode(), s.engine(), out);
            boolean made = new UpscaleEngine(s, line -> runningLog = line, () -> cancelRunning).run(src, out);
            u.setStatus(ClipUpscale.Status.DONE);
            u.setOutPath(made ? out.toString() : src.toString());
            u.setError(made ? null : "Video gốc đã ≥ " + s.shortSide() + "p – giữ nguyên");
            u.setFinishedAt(Instant.now());
            rows.save(u);
        } catch (UpscaleEngine.Cancelled e) {
            if (u != null) fail(u, e.getMessage());
        } catch (Throwable e) {
            log.warn("Nâng 4K clip {} lỗi: {}", clipId, e.toString());
            if (u != null) fail(u, e.getMessage() == null ? e.toString() : e.getMessage());
        } finally {
            runningClip = null;
            runningLog = null;
            cancelRunning = false;
        }
    }

    private void fail(ClipUpscale u, String msg) {
        u.setStatus(ClipUpscale.Status.FAILED);
        u.setError(msg != null && msg.length() > 1900 ? msg.substring(0, 1900) : msg);
        u.setFinishedAt(Instant.now());
        rows.save(u);
    }

    /** File 4K của clip (để phát / tải) – null nếu chưa có. */
    public Path fileOf(Long clipId) {
        return rows.findById(clipId).filter(u -> u.getStatus() == ClipUpscale.Status.DONE && u.getOutPath() != null)
                .map(u -> Path.of(u.getOutPath())).filter(Files::isRegularFile).orElse(null);
    }
}
