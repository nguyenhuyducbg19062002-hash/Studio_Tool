package ark.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import ark.config.Config;
import ark.entity.GeneratedFile;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.exception.GlobalExceptionHandler;
import ark.integration.byteplus.ArkClient;
import ark.integration.byteplus.ArkException;
import ark.integration.byteplus.Json;
import ark.integration.byteplus.Models;
import ark.integration.byteplus.SavedOutput;
import ark.integration.byteplus.VideoGenerator;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Chạy clip bằng video Seedance của 1Route (video.1route.dev).
 * Tách từ ScriptRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class ClipRunnerOneRoute {
    private final ScriptRunner sr;

    ClipRunnerOneRoute(ScriptRunner sr) {
        this.sr = sr;
    }

    /** Clip qua 1Route: gửi task (ảnh = link HTTPS công khai), hỏi tiến độ mỗi 15s, tải video về dự án. */
    void runOneRoute(ScriptClip clip, ScriptProject project, Consumer<String> say) throws Exception {
        Long clipId = clip.getId();
        ark.service.oneroute.OneRouteService.VideoModel m = ark.service.oneroute.OneRouteService.videoModel(project.getOnerouteModel());
        ark.integration.oneroute.OneRouteClient client = sr.oneroute.videoClient();
        String taskId;
        if (clip.getTaskId() == null) {
            String prompt = clip.getPrompt();
            if (prompt.length() > ark.service.oneroute.OneRouteService.PROMPT_MAX) {
                String compact = ClipRunnerApi888.compactPrompt(prompt);
                if (compact.length() > ark.service.oneroute.OneRouteService.PROMPT_MAX) {
                    throw new IllegalArgumentException(ClipRunnerApi888.promptTooLong(prompt.length(), ark.service.oneroute.OneRouteService.PROMPT_MAX, m.id()));
                }
                prompt = compact;
            }
            if (clip.refList().size() > m.maxImages()) {
                throw new IllegalArgumentException(m.id() + " chỉ nhận tối đa " + m.maxImages() + " ảnh, clip có " + clip.refList().size()
                        + " ảnh – đổi model 1Route trong Cấu hình chạy");
            }
            List<String> images = sr.api888Part.publicRefUrls(clip, project, "1Route", false, say);
            Map<String, Object> body = ark.service.oneroute.OneRouteService.videoBody(m, prompt, clip.getDuration(), project.getRatio(),
                    project.isGenerateAudio(), images);
            say.accept("Đang gửi task lên 1Route (" + m.id() + ", " + body.get("seconds") + "s)…");
            taskId = sr.send(clipId, "1Route · " + m.id(), () -> ScriptRunner.ONEROUTE_PREFIX + submit(client, body))
                    .substring(ScriptRunner.ONEROUTE_PREFIX.length());
            log.info("Clip {} ({}): gửi task 1Route {} model {}", clipId, clip.getCode(), taskId, m.id());
        } else {
            taskId = clip.getTaskId().substring(ScriptRunner.ONEROUTE_PREFIX.length());
            say.accept("Theo dõi tiếp task 1Route " + taskId);
        }
        ark.service.oneroute.OneRouteService.VideoDone done;
        try {
            done = sr.oneroute.await(client, taskId, say, () -> sr.halted(clipId));
        } catch (ark.service.oneroute.OneRouteService.VideoFailed e) {
            throw new ScriptRunner.TaskFailed("OneRouteFailed", e.getMessage());
        }
        if (done == null) {
            sr.throwIfStopped(clipId);
            sr.finish(clipId, ScriptClip.Status.CANCELLED, "Đã dừng theo dõi – 1Route không có lệnh huỷ nên task " + taskId + " vẫn chạy trên 1Route", true);
            return;
        }
        Path target = sr.freeTarget(project, clip, "mp4");
        say.accept("Đang tải video từ 1Route…");
        sr.oneroute.download(client, taskId, done.url(), target);
        GeneratedFile f = sr.fileLibrary.recordFor(project.getId(), new SavedOutput(target, null), "1r-" + m.id(), clip.getPrompt(),
                ScriptRunner.ONEROUTE_PREFIX + taskId);
        sr.updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.SUCCEEDED);
            c.setFileId(f.getId());
            c.setError(null);
            c.setFinishedAt(Instant.now());
        });
    }

    /** Gửi task, trả mã của 1Route. Lỗi 5xx / đứt kết nối sau khi gửi = không chắc đã nhận → tạm dừng, không tự gửi lại. */
    private static String submit(ark.integration.oneroute.OneRouteClient client, Map<String, Object> body) throws Exception {
        Map<String, Object> r;
        try {
            r = client.createVideo(body);
        } catch (ark.integration.oneroute.OneRouteException e) {
            if (e.status() >= 500) {
                throw new ScriptRunner.OneRouteUncertain("Không chắc 1Route đã nhận clip (HTTP " + e.status() + " khi gửi: " + e.getMessage()
                        + ") – xem lịch sử trên 1route.dev, tránh trả tiền 2 lần, rồi bấm Chạy");
            }
            throw e;
        } catch (java.net.ConnectException | java.nio.channels.UnresolvedAddressException e) {
            throw new IOException("Không kết nối được 1Route: " + GlobalExceptionHandler.describe(e), e);
        } catch (IOException e) {
            throw new ScriptRunner.OneRouteUncertain("Không chắc 1Route đã nhận clip (mất kết nối khi gửi: " + GlobalExceptionHandler.describe(e)
                    + ") – xem lịch sử trên 1route.dev, tránh trả tiền 2 lần, rồi bấm Chạy");
        }
        String taskId = Json.str(r, "id");
        if (taskId == null) throw new ScriptRunner.OneRouteUncertain("1Route không trả mã task – xem lịch sử trên 1route.dev rồi bấm Chạy");
        return taskId;
    }
}
