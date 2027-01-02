package ark.service;

import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import ark.entity.GeneratedFile;
import ark.entity.JobRecord;
import ark.service.access.WorkGate;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/** Live state of a running background job (logs, produced files, cancel flag). */
@Slf4j
@Getter
public class JobContext {
    private final String id;
    private final String type;
    private final String title;
    private final Instant createdAt;
    private final List<Long> fileIds = new CopyOnWriteArrayList<>();
    private final List<String> logLines = new ArrayList<>();
    private volatile boolean cancelled;
    private volatile boolean stoppedByApp;
    @Setter
    private volatile String taskId;
    @Setter
    private volatile JobRecord.Status status = JobRecord.Status.RUNNING;
    @Setter
    private volatile String error;

    /** Việc đã gửi ({@link #taskId}) chưa có kết quả về. */
    private volatile boolean awaitingResult;
    /** Đã gửi mà không rõ bên kia nhận chưa. */
    private volatile boolean maybeSent;
    private final WorkGate gate;
    private final Consumer<String> taskSaver;

    JobContext(String id, String type, String title, Instant createdAt, WorkGate gate, Consumer<String> taskSaver) {
        this.gate = gate;
        this.taskSaver = taskSaver;
        this.id = id;
        this.type = type;
        this.title = title;
        this.createdAt = createdAt;
    }

    public void log(String msg) {
        synchronized (logLines) {
            logLines.add("[" + LocalTime.now().withNano(0) + "] " + msg);
            if (logLines.size() > 2000) logLines.remove(0);
        }
        log.info("[job {}] {}", id, msg);
    }

    public List<String> logs() {
        synchronized (logLines) {
            return new ArrayList<>(logLines);
        }
    }

    /** Job cũ chạy tiếp: việc đã gửi và các file đã có từ trước. */
    void restore(String task, List<Long> files) {
        taskId = task;
        awaitingResult = true;
        fileIds.addAll(files);
    }

    /** Gửi việc tạo video: lưu mã việc vào DB ngay để app tắt giữa chừng thì lần sau lấy kết quả về. */
    public String send(Callable<String> submit) throws Exception {
        return gate.send(() -> {
            String id = submitOnce(submit);
            taskId = id;
            awaitingResult = true;
            try {
                taskSaver.accept(id);
            } catch (RuntimeException e) { // mã còn trong bộ nhớ và log; lúc job xong lưu lại lần nữa
                log.error("Job {}: chưa lưu được mã việc {}", this.id, id, e);
            }
            return id;
        });
    }

    /** Việc trả kết quả ngay, không có mã để hỏi lại (tạo ảnh): tắt app phải chờ nó xong. */
    public <T> T finishOnceStarted(Callable<T> work) throws Exception {
        return gate.send(() -> submitOnce(work));
    }

    /** Lỗi lúc gửi mà không phải lời từ chối rõ ràng: nhớ lại để báo người dùng đừng gửi lại ngay. */
    private <T> T submitOnce(Callable<T> work) throws Exception {
        try {
            return work.call();
        } catch (Exception e) {
            boolean refused = e instanceof IllegalArgumentException || e instanceof IllegalStateException && !(e instanceof ark.service.access.SubmitUncertain)
                    || e instanceof InterruptedException || ark.service.access.SubmitUncertain.notSent(e)
                    || e.getClass().getName().startsWith("ark.integration.") && !String.valueOf(e).matches("(?s).*HTTP 5\\d\\d.*");
            maybeSent = !refused;
            throw e;
        }
    }

    /** Vòng chờ phải thoát: người dùng bấm Dừng, hoặc app dừng việc nền. */
    public boolean isCancelled() {
        return cancelled || stoppedByApp();
    }

    /** Dừng vì app dừng việc nền, không phải người dùng bấm Dừng. Nhớ lại: cổng có thể mở lại trước khi job thoát xong. */
    boolean stoppedByApp() {
        if (!cancelled && !gate.running()) stoppedByApp = true;
        return stoppedByApp;
    }

    boolean cancelledByUser() {
        return cancelled;
    }

    public void addFile(GeneratedFile f) {
        awaitingResult = false;
        fileIds.add(f.getId());
    }

    public void cancel() {
        cancelled = true;
        log("Yêu cầu dừng…");
    }
}
