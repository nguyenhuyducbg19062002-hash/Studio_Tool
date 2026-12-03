package ark.service.veo;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.springframework.stereotype.Component;

import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.exception.GlobalExceptionHandler;
import ark.integration.byteplus.Json;
import ark.integration.veo.VeoClient;
import ark.integration.veo.VeoException;
import lombok.RequiredArgsConstructor;

/**
 * Chạy một clip trên Veo: bật engine nếu cần → gửi (hoặc theo dõi tiếp job đã gửi) → chờ xong → tải video về file đích.
 * Không ghi DB: trả kết quả cho ScriptRunner. Lỗi ném ra là {@link VeoException} / {@link VeoGaveUp} (xem {@link VeoErrorPolicy}).
 */
@Component
@RequiredArgsConstructor
public class VeoClipRunner {
    /** taskId của clip chạy qua engine Veo có tiền tố này (sau đó là jobId của engine). */
    public static final String TASK_PREFIX = "veo:";

    private static final long POLL_MS = 5_000;
    private static final int MAX_NET_ERRORS = 12;
    private static final int DOWNLOAD_TRIES = 4;

    private final VeoEngineService engine;
    private final VeoPromptBuilder prompts;

    /** Những gì runner cần từ ScriptRunner (ghi taskId, hỏi lệnh dừng, chỗ lưu video). */
    public interface Hooks {
        void say(String message);

        boolean cancelled();

        /** Lưu taskId ngay sau khi engine nhận job (backend tắt giữa chừng thì lần sau theo dõi tiếp). */
        void taskSubmitted(String taskId);

        /** File đích cho video (không ghi đè bản cũ). */
        Path target() throws IOException;
    }

    /** Kết quả: done = có video tại file; cancelled = người dùng dừng (job vẫn chạy trong engine). */
    public record Result(boolean done, Path file, String taskId, String modelId) {}

    public Result run(ScriptClip clip, ScriptProject project, Hooks h) throws Exception {
        VeoModels.VeoModel model = VeoModels.model(project.getVeoModel());
        h.say("Kiểm tra engine Veo…");
        try {
            engine.ensureRunning();
        } catch (IllegalStateException e) {
            throw new VeoGaveUp("Engine Veo không chạy: " + e.getMessage(), true, e);
        }
        VeoClient client = engine.client();
        String jobId = clip.getTaskId() == null ? submit(client, clip, project, model, h) : resume(clip, h);
        String taskId = TASK_PREFIX + jobId;

        Object result = waitDone(client, jobId, h);
        if (result == null) return new Result(false, null, taskId, model.id());
        if (!Boolean.TRUE.equals(Json.path(result, "success"))) throw VeoClient.failure(result);

        Path file = download(client, result, h);
        return new Result(true, file, taskId, model.id());
    }

    private String submit(VeoClient client, ScriptClip clip, ScriptProject project, VeoModels.VeoModel model, Hooks h) throws Exception {
        Map<String, Object> data = prompts.build(clip, project, model);
        List<String> accounts = engine.accountsFor(project.getVeoAccounts(), model);
        if (accounts.isEmpty()) {
            throw new VeoGaveUp("Không còn tài khoản Google Flow " + (model.ultraOnly() ? "Ultra " : "") + "dùng được cho " + model.name(), true, null);
        }
        h.say("Đang gửi clip lên Veo (" + model.name() + ", " + data.get("videoDuration") + "s, " + accounts.size() + " tài khoản)…");
        String jobId;
        try {
            jobId = client.submit(data, accounts);
        } catch (IOException e) {
            throw new VeoException(0, "ENGINE_UNREACHABLE", "Không gửi được clip tới engine Veo: " + GlobalExceptionHandler.describe(e), true, false);
        }
        h.taskSubmitted(TASK_PREFIX + jobId);
        return jobId;
    }

    private static String resume(ScriptClip clip, Hooks h) {
        String jobId = clip.getTaskId().substring(TASK_PREFIX.length());
        h.say("Theo dõi tiếp job Veo " + jobId);
        return jobId;
    }

    /** Chờ job xong; trả về "result" của engine, hoặc null nếu người dùng dừng. */
    private static Object waitDone(VeoClient client, String jobId, Hooks h) throws Exception {
        long nextPoll = 0;
        int netErrors = 0;
        while (true) {
            if (h.cancelled()) return null;
            if (System.currentTimeMillis() >= nextPoll) {
                Map<String, Object> j;
                try {
                    j = client.job(jobId);
                    netErrors = 0;
                } catch (IOException e) {
                    if (++netErrors > MAX_NET_ERRORS) {
                        throw new VeoException(0, "ENGINE_UNREACHABLE", "Mất kết nối engine Veo: " + GlobalExceptionHandler.describe(e), true, false);
                    }
                    h.say("Không hỏi được engine Veo (" + netErrors + "), thử lại sau 10s…");
                    nextPoll = System.currentTimeMillis() + 10_000;
                    continue;
                }
                String status = Json.str(j, "status");
                if ("done".equals(status)) {
                    Object r = Json.path(j, "result");
                    return r == null ? Map.of() : r;
                }
                String acc = Json.str(j, "account");
                h.say("Veo: " + ("running".equals(status) ? "đang tạo" + (acc != null ? " (" + acc + ")" : "") : "đang xếp hàng"));
                nextPoll = System.currentTimeMillis() + POLL_MS;
            }
            Thread.sleep(1000);
        }
    }

    /** Video đã tạo (đã tốn credit) → lỗi tải thì chỉ tải lại, không tạo lại. */
    private static Path download(VeoClient client, Object result, Hooks h) throws Exception {
        Object media = Json.path(result, "media");
        Object first = media instanceof List<?> l && !l.isEmpty() ? l.get(0) : media;
        String url = Json.str(first, "downloadUrl");
        if (url == null) url = Json.str(first, "url");
        if (url == null) throw new VeoException(0, "NO_VIDEO_URL", "Veo báo xong nhưng không có link video", true, false);
        String account = Json.str(result, "account");
        Path target = h.target();
        h.say("Đang tải video Veo…");
        for (int i = 1; ; i++) {
            try {
                client.download(url, account, target);
                return target;
            } catch (IOException e) {
                if (i >= DOWNLOAD_TRIES) throw e;
                h.say("Tải video Veo lỗi (" + i + "/" + DOWNLOAD_TRIES + "), thử lại sau 5s…");
                Thread.sleep(5000);
            }
        }
    }
}
