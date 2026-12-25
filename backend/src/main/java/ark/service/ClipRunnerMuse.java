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
 * Chạy clip bằng Muse (muse.ai qua Chrome, MuseService).
 * Tách từ ScriptRunner.java ngày 25/12/2026 (giữ nguyên logic).
 */
final class ClipRunnerMuse {
    private final ScriptRunner sr;

    ClipRunnerMuse(ScriptRunner sr) {
        this.sr = sr;
    }

    void runMuse(ScriptClip clip, ScriptProject project, Consumer<String> say) throws Exception {
        Long clipId = clip.getId();
        // taskId "muse:<tài khoản>|<url đoạn chat>" (bản cũ: "muse:<url>" = tài khoản 1)
        String thread = clip.getTaskId() != null && clip.getTaskId().length() > ScriptRunner.MUSE_PREFIX.length()
                ? clip.getTaskId().substring(ScriptRunner.MUSE_PREFIX.length()) : null;
        List<Path> images = thread == null ? sr.refImages(clip, project, 30, "Muse") : List.of();
        int seconds = Math.max(4, Math.min(30, clip.getDuration()));
        if (thread == null) sr.markSent(clipId, "Muse · muse.ai");
        Path target = sr.freeTarget(project, clip, "mp4");
        MuseService.Result r;
        try {
            r = sr.muse.generate(clip.getPrompt(), images, seconds, project.getRatio(), thread, target, say,
                    tok -> sr.updateClip(clipId, c -> c.setTaskId(ScriptRunner.MUSE_PREFIX + tok)), () -> sr.cancelRequested.contains(clipId));
        } catch (InterruptedException e) {
            if (!sr.cancelRequested.contains(clipId)) throw e;
            sr.finish(clipId, ScriptClip.Status.CANCELLED, e.getMessage(), true);
            return;
        }
        GeneratedFile f = sr.fileLibrary.recordFor(project.getId(), new SavedOutput(target, null), "muse-web", clip.getPrompt(),
                ScriptRunner.MUSE_PREFIX + MuseService.token(r.account(), r.threadUrl()));
        sr.updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.SUCCEEDED);
            c.setFileId(f.getId());
            c.setError(null);
            c.setFinishedAt(Instant.now());
        });
    }
}
