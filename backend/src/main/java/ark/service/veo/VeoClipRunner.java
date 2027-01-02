package ark.service.veo;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Component;

import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.VeoAccount;
import ark.exception.GlobalExceptionHandler;
import ark.integration.flow.FlowErrors;
import ark.integration.flow.FlowException;
import ark.integration.veo.VeoException;
import ark.service.access.SubmitUncertain;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Chạy một clip trên Veo (Google Flow, code Java): chọn tài khoản rảnh → tải ảnh + gửi tạo video → chờ xong → tải video.
 * Tài khoản lỗi (hết phiên, hết credit, hết lượt ngày, 403) bị loại tạm thời và clip chuyển sang tài khoản khác.
 * Không ghi DB: trả kết quả cho ScriptRunner. Lỗi ném ra là {@link VeoException} / {@link VeoGaveUp} (xem {@link VeoErrorPolicy}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VeoClipRunner {
    /** taskId của clip chạy Veo: "veo:&lt;id tài khoản&gt;:&lt;video id&gt;" (theo dõi tiếp được sau khi backend khởi động lại). */
    public static final String TASK_PREFIX = "veo:";

    private static final long WAIT_SLOT_MS = 2_000;
    /** Số lần tự gửi lại khi Google chặn tạm lúc gửi (mỗi lần chờ tài khoản hết nghỉ 10–60s), quá thì báo lỗi như cũ. */
    static final int MAX_BUSY_RETRIES = 6;

    private final VeoPromptBuilder prompts;
    private final VeoAccountPool pool;
    private final FlowVideoService videos;

    /** Những gì runner cần từ ScriptRunner (ghi taskId, hỏi lệnh dừng, chỗ lưu video). */
    public interface Hooks {
        void say(String message);

        boolean cancelled();

        /** Gửi và lưu taskId ngay sau khi Flow nhận lệnh (backend tắt giữa chừng thì lần sau theo dõi tiếp). */
        String send(java.util.concurrent.Callable<String> submit) throws Exception;

        /** File đích cho video (không ghi đè bản cũ). */
        Path target() throws IOException;
    }

    /** Kết quả: done = có video tại file; cancelled = người dùng dừng. */
    public record Result(boolean done, Path file, String taskId, String modelId) {}

    public Result run(ScriptClip clip, ScriptProject project, Hooks h) throws Exception {
        VeoModels.VeoModel model = VeoModels.model(project.getVeoModel());
        String[] resume = parseTask(clip.getTaskId());
        if (resume != null) return resume(Long.valueOf(resume[0]), resume[1], model, h);

        FlowVideoService.Request req = prompts.build(clip, project, model);
        List<VeoAccount> list = pool.candidates(project.getVeoAccounts(), model);
        if (list.isEmpty()) {
            throw new VeoGaveUp("Chưa có tài khoản Google Flow " + (model.ultraOnly() ? "Ultra " : "Pro / Ultra ")
                    + "dùng được cho " + model.name() + " – thêm / kiểm tra tài khoản ở trang Veo", true, null);
        }
        String lastAccountError = null;
        int busy = 0;
        while (true) {
            if (!pool.anyUsable(list)) {
                throw new VeoGaveUp("Hết tài khoản Google Flow dùng được" + (lastAccountError != null ? " – " + lastAccountError : ""), true, null);
            }
            VeoAccount a = pool.acquire(list);
            if (a == null) { // mọi tài khoản đang đủ số clip chạy cùng lúc
                if (h.cancelled()) return new Result(false, null, null, model.id());
                h.say("Chờ tài khoản Google Flow rảnh…");
                Thread.sleep(WAIT_SLOT_MS);
                continue;
            }
            String[] submitted = new String[1];
            try {
                h.say("Tài khoản " + a.getName() + ": chuẩn bị…");
                Long accountId = a.getId();
                FlowVideoService.Result r = videos.generate(accountId, req, h::cancelled, m -> h.say(a.getName() + ": " + m),
                        submit -> h.send(() -> {
                            try {
                                return submitted[0] = TASK_PREFIX + accountId + ":" + submit.call();
                            } catch (FlowException e) {
                                if (unclear(e)) throw uncertain(e);
                                throw e;
                            } catch (IOException e) {
                                if (SubmitUncertain.notSent(e)) throw e;
                                throw uncertain(e);
                            }
                        }));
                Path file = h.target();
                h.say("Đang tải video Veo…");
                download(r.url(), file, accountId, h);
                return new Result(true, file, TASK_PREFIX + accountId + ":" + r.videoId(), model.id());
            } catch (InterruptedException e) {
                if (h.cancelled()) return new Result(false, null, submitted[0], model.id());
                throw e;
            } catch (FlowException e) {
                if (submitted[0] != null && !jobFailed(e.code())) throw toVeo(e); // video còn đó: không đổi tài khoản gửi lại
                if (FlowErrors.isAccount(e.kind())) {
                    FlowErrors.Explanation x = FlowErrors.explain(e);
                    lastAccountError = a.getName() + ": " + x.title();
                    pool.bench(a.getId(), e.kind(), x.title());
                    log.info("Veo: loại tạm tài khoản {} ({}), chuyển clip {} sang tài khoản khác", a.getName(), x.title(), clip.getCode());
                    h.say("Tài khoản " + a.getName() + " lỗi (" + x.title() + ") – chuyển tài khoản khác");
                    continue;
                }
                if (e.kind() == FlowErrors.Kind.BUSY && submitted[0] == null && ++busy <= MAX_BUSY_RETRIES) {
                    // Google chặn tạm lúc gửi (chưa tạo video, chưa tốn credit): tài khoản đã được cho nghỉ (FlowRpcGate),
                    // lần gửi sau tự chờ hết nghỉ – không tính là một lần thử của clip
                    // còn tài khoản khác không bị chặn → lần lặp sau pool.acquire chọn tài khoản đó, gửi ngay (cookie + captcha khác)
                    long s = (videos.cooldownLeft(a.getId()) + 999) / 1000;
                    h.say("Tài khoản " + a.getName() + ": Google chặn tạm vì gửi dồn dập – "
                            + (pool.anyFresh(list, a.getId()) ? "đổi sang tài khoản khác gửi ngay" : "gửi lại sau " + s + "s")
                            + " (" + busy + "/" + MAX_BUSY_RETRIES + ")");
                    log.info("Veo: clip {} bị Google chặn tạm ({}) – chờ {}s rồi gửi lại", clip.getCode(), e.code(), s);
                    continue;
                }
                throw toVeo(e);
            } catch (IOException e) {
                if (SubmitUncertain.notSent(e)) throw e;
                throw new VeoException(0, "NETWORK", "Lỗi mạng khi gọi Google Flow: " + GlobalExceptionHandler.describe(e), true, false);
            } finally {
                pool.release(a.getId());
            }
        }
    }

    static final String NO_ANSWER = "NO_VIDEO_ID";
    public static final String JOB_MISSING = "JOB_MISSING";

    /** Google báo video đã nhận nhưng tạo hỏng (chỉ khi đó mới được bỏ mã, gửi lại). */
    public static boolean jobFailed(String code) {
        return code != null && (code.startsWith("PUBLIC_ERROR") || code.startsWith("FLOW_VIDEO"));
    }

    /** Lúc gửi: máy chủ lỗi hoặc trả lời thiếu mã, không phải lời từ chối. */
    private static boolean unclear(FlowException e) {
        return e.kind() == FlowErrors.Kind.NETWORK || e.code().equals(NO_ANSWER) || e.code().equals("FLOW_RPC_EMPTY");
    }

    private static SubmitUncertain uncertain(Exception e) {
        return SubmitUncertain.of("Google Flow", "trang Google Flow của tài khoản đó", e);
    }

    /** Theo dõi tiếp video đã gửi (taskId có tài khoản + video id). */
    private Result resume(Long accountId, String videoId, VeoModels.VeoModel model, Hooks h) throws Exception {
        String taskId = TASK_PREFIX + accountId + ":" + videoId;
        try {
            String url = videos.resume(accountId, videoId, h::cancelled, h::say);
            Path file = h.target();
            download(url, file, accountId, h);
            return new Result(true, file, taskId, model.id());
        } catch (InterruptedException e) {
            if (h.cancelled()) return new Result(false, null, taskId, model.id());
            throw e;
        } catch (FlowException e) {
            throw toVeo(e);
        } catch (java.util.NoSuchElementException e) {
            throw new VeoException(404, JOB_MISSING, "Tài khoản Google đã tạo video này không còn trong app nên không lấy về được – mở Google Flow bằng tài khoản đó để tải, "
                    + "hoặc bấm “Tạo lại” để gửi mới", true, false);
        }
    }

    /** Video đã tạo (đã tốn credit) → lỗi tải thì chỉ tải lại, không tạo lại. */
    private void download(String url, Path target, Long accountId, Hooks h) throws Exception {
        for (int i = 1; ; i++) {
            try {
                videos.download(url, target, accountId);
                return;
            } catch (IOException e) {
                if (i >= 4) throw new VeoException(0, "DOWNLOAD_FAILED", "Video đã tạo nhưng tải về lỗi: " + e.getMessage(), true, false);
                h.say("Tải video Veo lỗi (" + i + "/4), thử lại sau 5s…");
                Thread.sleep(5000);
            }
        }
    }

    /** "veo:12:abcd" → ["12", "abcd"]; taskId kiểu cũ (engine Node) / khác → null (gửi lại). */
    static String[] parseTask(String taskId) {
        if (taskId == null || !taskId.startsWith(TASK_PREFIX)) return null;
        String[] p = taskId.substring(TASK_PREFIX.length()).split(":", 2);
        return p.length == 2 && p[0].matches("\\d+") && !p[1].isBlank() ? p : null;
    }

    /** Lỗi Flow → VeoException (giữ mã Google + giải thích tiếng Việt) cho VeoErrorPolicy. */
    static VeoException toVeo(FlowException e) {
        FlowErrors.Explanation x = FlowErrors.explain(e);
        String msg = x.title() + (x.hint().isEmpty() ? "" : " – " + x.hint()) + " (" + e.getMessage() + ")";
        return new VeoException(e.httpStatus(), e.code(), msg, e.retryable(), FlowErrors.isAccount(e.kind()));
    }
}
