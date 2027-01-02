package ark.service.veo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.dto.JobDto;
import ark.entity.GeneratedFile;
import ark.entity.VeoAccount;
import ark.integration.byteplus.SavedOutput;
import ark.integration.flow.FlowErrors;
import ark.integration.flow.FlowException;
import ark.integration.flow.FlowImageRequests;
import ark.service.FileLibraryService;
import ark.service.JobService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Trang Tạo ảnh / Tạo video ở chế độ Veo (Google Flow): chạy như một tác vụ (job) giống BytePlus, kết quả vào thư viện
 * (output/images, output/videos). Chọn tài khoản Google rảnh, tài khoản lỗi (hết quota / hết phiên…) bị loại tạm và
 * việc chuyển sang tài khoản khác.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlowGenerationService {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final Config config;
    private final JobService jobs;
    private final FileLibraryService fileLibrary;
    private final VeoAccountPool pool;
    private final FlowVideoService flow;

    /** Tạo ảnh Banana: {prompt, model, ratio, count (1–4), refs}. */
    public JobDto image(Map<String, Object> body) {
        String prompt = text(body, "prompt");
        String modelId = FlowImageRequests.model(str(body.get("model"))).id();
        String ratio = str(body.get("ratio")) == null ? "16:9" : str(body.get("ratio"));
        int count = Math.max(1, Math.min(4, num(body.get("count"), 1)));
        List<Path> refs = localRefs(body.get("refs"));
        String name = FlowImageRequests.model(modelId).name();
        return jobs.create("image", "Tạo ảnh – " + name + " (Google Flow)", Boolean.TRUE.equals(body.get("payAgain")), ctx -> {
            Path dir = config.outputDir().resolve("images");
            Files.createDirectories(dir);
            for (int i = 1; i <= count; i++) {
                if (ctx.isCancelled()) return;
                Path target = dir.resolve("flow_" + LocalDateTime.now().format(STAMP) + "_" + i + ".jpg");
                int n = i;
                withAccount(VeoAccountPool.Kind.IMAGE, ctx, a -> {
                    String url = flow.generateImage(a.getId(), prompt, modelId, ratio, refs, m -> ctx.log("Ảnh " + n + "/" + count + " · " + a.getName() + ": " + m),
                            ctx::finishOnceStarted);
                    flow.download(url, target, a.getId());
                    return null;
                });
                GeneratedFile f = fileLibrary.record(new SavedOutput(target, null), "flow-" + modelId, prompt, null, ctx.getId());
                ctx.addFile(f);
                ctx.log("Đã lưu " + target.getFileName());
            }
        });
    }

    /** Tạo video Veo / Omni: {prompt, model, ratio, duration, refImages}. */
    public JobDto video(Map<String, Object> body) {
        String prompt = text(body, "prompt");
        VeoModels.VeoModel model = VeoModels.model(str(body.get("model")));
        String ratio = "9:16".equals(str(body.get("ratio"))) ? "9:16" : "16:9";
        List<Path> refs = localRefs(body.get("refImages"));
        if (refs.size() > model.maxImages()) {
            throw new IllegalArgumentException(model.name() + " nhận tối đa " + model.maxImages() + " ảnh tham chiếu (đang chọn " + refs.size() + ")");
        }
        int seconds = VeoModels.seconds(model.id(), num(body.get("duration"), 8), refs.isEmpty());
        return jobs.create("video", "Tạo video – " + model.name() + " (Google Flow)", Boolean.TRUE.equals(body.get("payAgain")), ctx -> {
            Path dir = config.outputDir().resolve("videos");
            Files.createDirectories(dir);
            Path target = dir.resolve("veo_" + LocalDateTime.now().format(STAMP) + ".mp4");
            ctx.log(model.name() + " · " + seconds + " giây · " + ratio + (refs.isEmpty() ? "" : " · " + refs.size() + " ảnh tham chiếu"));
            String[] videoId = new String[1];
            withAccount(VeoAccountPool.Kind.VIDEO, ctx, a -> {
                FlowVideoService.Result r = flow.generate(a.getId(), new FlowVideoService.Request(prompt, model.id(), ratio, seconds, refs),
                        ctx::isCancelled, m -> ctx.log(a.getName() + ": " + m), submit -> ctx.send(() -> {
                            videoId[0] = submit.call();
                            return VeoClipRunner.TASK_PREFIX + a.getId() + ":" + videoId[0];
                        }));
                ctx.log("Đang tải video về…");
                flow.download(r.url(), target, a.getId());
                return null;
            });
            GeneratedFile f = fileLibrary.record(new SavedOutput(target, null), "veo-" + model.id(), prompt, videoId[0], ctx.getId());
            ctx.addFile(f);
            ctx.log("Đã lưu " + target.getFileName());
        });
    }

    interface AccountTask<T> {
        T run(VeoAccount a) throws Exception;
    }

    /** Chạy việc trên một tài khoản Google rảnh; lỗi tài khoản → loại tạm và thử tài khoản khác. */
    private <T> T withAccount(VeoAccountPool.Kind kind, ark.service.JobContext ctx, AccountTask<T> task) throws Exception {
        Consumer<String> say = ctx::log;
        List<VeoAccount> list = pool.candidates(null, VeoModels.model(VeoModels.DEFAULT_MODEL));
        if (list.isEmpty()) throw new IllegalStateException("Chưa có tài khoản Google Flow dùng được – thêm / kiểm tra tài khoản ở trang Veo");
        while (true) {
            if (!pool.anyUsable(list)) throw new IllegalStateException("Hết tài khoản Google Flow dùng được (đều đang bị loại tạm – xem trang Veo)");
            VeoAccount a = pool.acquire(list, kind);
            if (a == null) {
                if (ctx.isCancelled()) throw new InterruptedException("cancel");
                say.accept("Chờ tài khoản Google Flow rảnh…");
                Thread.sleep(2000);
                continue;
            }
            try {
                return task.run(a);
            } catch (FlowException e) {
                FlowErrors.Explanation x = FlowErrors.explain(e);
                if (!FlowErrors.isAccount(e.kind()) || ctx.isAwaitingResult() && !VeoClipRunner.jobFailed(e.code())) { // đã gửi: không gửi sang tài khoản khác
                    throw new IllegalStateException("Google Flow: " + x.title() + (x.hint().isEmpty() ? "" : " – " + x.hint()) + " (" + e.getMessage() + ")", e);
                }
                pool.bench(a.getId(), e.kind(), x.title());
                say.accept("Tài khoản " + a.getName() + " lỗi (" + x.title() + ") – chuyển tài khoản khác");
            } finally {
                pool.release(a.getId(), kind);
            }
        }
    }

    /** Ảnh tham chiếu phải là file trên máy (file:&lt;id&gt; của thư viện hoặc đường dẫn). */
    private List<Path> localRefs(Object refs) {
        List<Path> out = new ArrayList<>();
        if (!(refs instanceof List<?> l)) return out;
        for (Object o : l) {
            String r = str(o);
            if (r == null || r.isBlank()) continue;
            Path p;
            if (r.startsWith(FileLibraryService.FILE_REF_PREFIX)) {
                p = fileLibrary.pathOf(fileLibrary.get(Long.valueOf(r.substring(FileLibraryService.FILE_REF_PREFIX.length()))));
            } else if (r.startsWith("http") || r.startsWith("asset://") || r.startsWith("data:")) {
                throw new IllegalArgumentException("Veo chỉ nhận ảnh tham chiếu là file trên máy / trong thư viện (không nhận link hoặc asset://)");
            } else {
                p = Path.of(r);
            }
            if (!Files.isRegularFile(p)) throw new IllegalArgumentException("Ảnh tham chiếu không còn trên máy: " + p.getFileName());
            out.add(p.toAbsolutePath());
        }
        return out;
    }

    private static String text(Map<String, Object> body, String key) {
        String s = str(body.get(key));
        if (s == null || s.isBlank()) throw new IllegalArgumentException("Chưa nhập prompt");
        return s.trim();
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static int num(Object o, int def) {
        try {
            return o == null ? def : (int) Double.parseDouble(String.valueOf(o));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
