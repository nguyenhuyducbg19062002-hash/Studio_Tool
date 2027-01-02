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
 * Chạy clip bằng Veo (Google Flow qua ark.service.veo.VeoClipRunner), lỗi Veo và chuyển dự phòng sang Seedance.
 * Tách từ ScriptRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class ClipRunnerVeo {
    private final ScriptRunner sr;

    ClipRunnerVeo(ScriptRunner sr) {
        this.sr = sr;
    }

    /** Chạy clip bằng VeoClipRunner rồi ghi kết quả vào DB / thư viện. */
    void runVeo(ScriptClip clip, ScriptProject project, Consumer<String> say) throws Exception {
        Long clipId = clip.getId();
        ark.service.veo.VeoClipRunner.Result r = sr.veoRunner.run(clip, project, new ark.service.veo.VeoClipRunner.Hooks() {
            public void say(String message) {
                say.accept(message);
            }

            public boolean cancelled() {
                return sr.halted(clipId);
            }

            public String send(java.util.concurrent.Callable<String> submit) throws Exception {
                return sr.send(clipId, "Veo · " + project.getVeoModel(), submit);
            }

            public Path target() throws IOException {
                return sr.freeTarget(project, clip, "mp4");
            }
        });
        if (!r.done()) {
            sr.throwIfStopped(clipId);
            sr.finish(clipId, ScriptClip.Status.CANCELLED, r.taskId() == null ? "Đã dừng theo yêu cầu"
                    : "Đã dừng theo dõi – Google Flow không huỷ được video đã gửi nên video vẫn được tạo trên Flow (đã tốn credit)", false);
            return;
        }
        GeneratedFile f = sr.fileLibrary.recordFor(project.getId(), new SavedOutput(r.file(), null), "veo-" + r.modelId(), clip.getPrompt(), r.taskId());
        sr.updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.SUCCEEDED);
            c.setFileId(f.getId());
            c.setError(null);
            c.setFinishedAt(Instant.now());
        });
    }
    /** Thực hiện quyết định của VeoErrorPolicy cho clip Veo bị lỗi. */
    void handleVeoError(Long clipId, ScriptProject project, Exception e) {
        boolean sent = sr.clips.findById(clipId).map(c -> c.getTaskId() != null && c.getTaskId().startsWith(ScriptRunner.VEO_PREFIX)).orElse(false);
        if (sent && e instanceof ark.integration.veo.VeoException ve && !ark.service.veo.VeoClipRunner.jobFailed(ve.code())) {
            keepFollowing(clipId, project, ve);
            return;
        }
        if (sent) sr.updateClip(clipId, c -> c.setTaskId(null)); // Google báo video hỏng thật
        int max = project == null ? 3 : project.getMaxAttempts();
        int attempt = sr.clips.findById(clipId).map(ScriptClip::getAttempt).orElse(0) + 1;
        boolean fallback = project != null && project.isVeoFallback();
        ark.service.veo.VeoErrorPolicy.Decision d = ark.service.veo.VeoErrorPolicy.decide(e, attempt, max, fallback);
        if (project != null && e instanceof ark.integration.veo.VeoException ve && ve.code().contains("UNUSUAL_ACTIVITY")) {
            // Google tạm chặn vì gửi dồn dập → cả dự án nghỉ 2 phút rồi mới gửi tiếp (gửi ngay sẽ bị chặn tiếp)
            sr.updateProject(project.getId(), x -> x.setCooldownUntil(Instant.now().plusSeconds(120)));
        }
        switch (d.action()) {
            case RETRY -> sr.errors.transient_(clipId, project, d.message(), true);
            case FALLBACK -> {
                if (!fallbackToSeedance(clipId, project, d.message())) sr.finish(clipId, ScriptClip.Status.FAILED, d.message(), true);
            }
            case PAUSE -> {
                sr.requeue(clipId, d.message());
                sr.pause(project, d.message() + " – " + ScriptRunner.WAIT_ACCOUNT
                        + " (hoặc sửa / thêm tài khoản ở trang Veo, bật “Veo lỗi thì chuyển sang Seedance”)");
            }
            case FAIL -> sr.finish(clipId, ScriptClip.Status.FAILED, d.message(), true);
        }
    }
    /** Video đã gửi và chưa hỏng: không gửi lại, không chuyển Seedance. */
    private void keepFollowing(Long clipId, ScriptProject project, ark.integration.veo.VeoException e) {
        String msg = ark.service.veo.VeoErrorPolicy.label(e);
        if (e.account()) {
            sr.requeue(clipId, msg);
            sr.pause(project, msg + " – đăng nhập lại tài khoản này ở trang Veo rồi bấm Chạy, app lấy tiếp video đã gửi");
        } else if (ark.service.veo.VeoClipRunner.JOB_MISSING.equals(e.code())) {
            sr.finish(clipId, ScriptClip.Status.FAILED, msg, false);
        } else {
            sr.errors.transient_(clipId, project, msg, false);
        }
    }
    /**
     * Chuyển clip sang Seedance (chạy lại từ đầu bằng nguồn Seedance của dự án).
     *
     * @return false nếu không chuyển được (dự án không chạy Veo / clip đã ở Seedance)
     */
    boolean fallbackToSeedance(Long clipId, ScriptProject project, String why) {
        if (project == null || !project.isVeo()) return false;
        ScriptClip c = sr.clips.findById(clipId).orElse(null);
        if (c == null || "SEEDANCE".equals(c.getEngine())) return false;
        String src = switch (project.getProvider()) {
            case "BOTSD" -> "BOTSD";
            case "API888" -> "888API";
            case "BOYESIR" -> "boyesir";
            case "ONEROUTE" -> "1Route";
            case "VIPPROMPT" -> "Vipprompt";
            case "MUSE" -> "Muse";
            default -> "BytePlus";
        };
        log.info("Clip {} chuyển Veo → Seedance ({}): {}", c.getCode(), src, why);
        sr.updateClip(clipId, x -> {
            x.setEngine("SEEDANCE");
            x.setFallbackReason(why);
            x.setTaskId(null);
            x.setAttempt(0);
            x.setStatus(ScriptClip.Status.PENDING);
            x.setError("Veo không làm được → đã chuyển sang Seedance (" + src + "): " + why);
            x.setRunPriority(Math.max(x.getRunPriority(), 1));
        });
        return true;
    }
}
