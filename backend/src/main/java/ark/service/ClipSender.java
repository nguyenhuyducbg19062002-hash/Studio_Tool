package ark.service;

import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.Callable;

import ark.entity.ScriptClip;
import ark.service.access.SubmitUncertain;

/**
 * Gửi clip tốn tiền đúng một lần: đánh dấu "đang gửi" trước, lưu mã việc ngay khi có. Chưa có mã mà không chắc bên kia đã nhận thì giữ
 * dấu ({@link ScriptClip#maybeSent}) để không hàng chờ nào gửi lại.
 */
@lombok.extern.slf4j.Slf4j
final class ClipSender {
    private final ScriptRunner sr;

    ClipSender(ScriptRunner sr) {
        this.sr = sr;
    }

    /** Cổng đã đóng thì không gửi; tắt app phải chờ đoạn này. @param submit gửi và trả mã việc đủ tiền tố */
    String send(Long clipId, String via, Callable<String> submit) throws Exception {
        return sr.gate.send(() -> {
            sr.updateClip(clipId, c -> {
                c.setSentVia(via);
                c.setTaskId(null); // mã cũ (nếu có) là việc đã hỏng thật
                c.setSendingAt(Instant.now());
            });
            String task;
            try {
                task = submit.call();
            } catch (SubmitUncertain e) {
                throw e;
            } catch (Exception e) {
                if (unclear(e)) throw SubmitUncertain.of(name(via), "lịch sử bên đó", e);
                sr.updateClip(clipId, c -> c.setSendingAt(null));
                throw e;
            }
            log.info("Clip {}: {} đã nhận, mã việc {}", clipId, via, task);
            saveTask(clipId, via, task);
            return task;
        });
    }

    private static final int SAVE_TRIES = 5;
    private static final long SAVE_GAP_MS = 500;

    private void saveTask(Long clipId, String via, String task) throws InterruptedException {
        for (int i = 1; ; i++) {
            try {
                sr.updateClip(clipId, c -> {
                    c.setTaskId(task);
                    c.setSendingAt(null);
                });
                return;
            } catch (RuntimeException e) {
                log.error("Clip {}: không lưu được mã việc {} ({}), lần {}", clipId, task, via, i, e);
                if (i < SAVE_TRIES) {
                    Thread.sleep(SAVE_GAP_MS);
                    continue;
                }
                throw new SubmitUncertain("Chưa chắc lưu được clip này: " + name(via) + " đã nhận (mã " + task + ", đã tính tiền) nhưng app không ghi được vào máy"
                        + " – kiểm tra ổ đĩa còn trống, lấy video bằng mã đó ở " + name(via) + "; bấm “Tạo lại” là gửi mới, tính tiền lần nữa.", e);
            }
        }
    }

    private static String name(String via) {
        return via.split(" · ")[0];
    }

    /** Lỗi không phải lời từ chối của nhà cung cấp và cũng không chắc là chưa gửi. */
    private static boolean unclear(Exception e) {
        if (e.getClass().getName().startsWith("ark.integration.") || e instanceof InterruptedException) return false;
        if (e instanceof IOException) return !SubmitUncertain.notSent(e);
        return !(e instanceof IllegalArgumentException || e instanceof IllegalStateException) && e instanceof RuntimeException;
    }

    /** Dừng cả dự án rồi báo ở đúng clip. */
    void unsure(Long clipId, ark.entity.ScriptProject project, SubmitUncertain e) {
        log.warn("Clip {}: không chắc đã gửi – {}", clipId, e.detail());
        sr.pause(project, e.getMessage());
        markUnsure(clipId, e.getMessage());
    }

    private void markUnsure(Long clipId, String why) {
        sr.updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.FAILED);
            if (c.getSendingAt() == null) c.setSendingAt(Instant.now());
            c.setFinishedAt(Instant.now());
            c.setError(why);
        });
    }

    /** App chết đúng lúc đang gửi, chưa kịp có mã việc (bản cũ để lại ở hàng chờ): để người dùng quyết. */
    void failUnsure() {
        for (ScriptClip c : sr.clips.findByStatusAndTaskIdNullAndSendingAtNotNull(ScriptClip.Status.PENDING)) {
            if (!sr.isActive(c.getId())) markUnsure(c.getId(), lost(c));
        }
        for (ScriptClip c : sr.clips.findByStatus(ScriptClip.Status.GENERATING)) {
            if (sr.isActive(c.getId()) || c.getTaskId() != null || c.getSendingAt() == null) continue;
            markUnsure(c.getId(), lost(c));
        }
    }

    private static String lost(ScriptClip c) {
        return SubmitUncertain.of(c.getSentVia() == null ? "nhà cung cấp" : name(c.getSentVia()), "lịch sử bên đó", "").getMessage();
    }
}
