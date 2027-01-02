package ark.service;

import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.entity.JobRecord;
import ark.integration.byteplus.ArkClient;
import ark.integration.byteplus.Json;
import ark.integration.byteplus.SavedOutput;
import ark.integration.byteplus.VideoGenerator;
import ark.service.access.WorkGate;
import ark.service.veo.FlowVideoService;
import ark.service.veo.VeoClipRunner;
import lombok.RequiredArgsConstructor;

/**
 * Trang Tạo video: app dừng khi video đã gửi (có mã việc) → lúc app chạy lại và còn quyền thì theo dõi tiếp đúng việc đó rồi tải về,
 * không gửi lại.
 */
@Service
@RequiredArgsConstructor
public class JobResumer {
    private static final String BOYESIR = "boyesir:";

    private final WorkGate gate;
    private final JobService jobs;
    private final Config config;
    private final FileLibraryService fileLibrary;
    private final FlowVideoService flow;
    private final BoyesirService boyesir;

    @Scheduled(fixedDelay = 5000, initialDelay = 8000)
    public void tick() {
        if (!gate.acceptsNew()) return;
        for (JobRecord r : jobs.interruptedVideos()) {
            String task = r.getTaskId();
            jobs.resume(r, ctx -> {
                ctx.log("Lấy tiếp kết quả của việc đã gửi " + task + " (không gửi lại)…");
                if (task.startsWith(VeoClipRunner.TASK_PREFIX)) veo(ctx, task);
                else if (task.startsWith(BOYESIR)) boyesir(ctx, task);
                else bytePlus(ctx, task);
            });
        }
    }

    private void bytePlus(JobContext ctx, String task) throws Exception {
        ArkClient client = ArkClient.from(config);
        var done = VideoGenerator.waitFor(client, task, ctx::log, ctx::isCancelled);
        if (done == null) return;
        for (SavedOutput o : VideoGenerator.downloadOutputs(client, done, config.outputDir(), ctx::log)) {
            ctx.addFile(fileLibrary.record(o, Json.str(done, "model"), null, task, ctx.getId()));
        }
    }

    private void veo(JobContext ctx, String task) throws Exception {
        String[] p = task.split(":", 3);
        Long account = Long.valueOf(p[1]);
        String url = flow.resume(account, p[2], ctx::isCancelled, ctx::log);
        Path target = target("veo_", ctx);
        flow.download(url, target, account);
        ctx.addFile(fileLibrary.record(new SavedOutput(target, null), "veo", null, p[2], ctx.getId()));
    }

    private void boyesir(JobContext ctx, String task) throws Exception {
        var client = boyesir.client();
        BoyesirService.Outcome o = boyesir.await(client, task.substring(BOYESIR.length()), ctx::log, ctx::isCancelled);
        if (o.cancelled()) return;
        Path target = target("boyesir_", ctx);
        client.download(o.url(), target);
        ctx.addFile(fileLibrary.record(new SavedOutput(target, o.url()), "boyesir", null, task, ctx.getId()));
    }

    private Path target(String prefix, JobContext ctx) throws java.io.IOException {
        Path dir = config.outputDir().resolve("videos");
        Files.createDirectories(dir);
        return dir.resolve(prefix + ctx.getId() + ".mp4");
    }
}
