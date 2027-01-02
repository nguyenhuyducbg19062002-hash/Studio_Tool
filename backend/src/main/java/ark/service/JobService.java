package ark.service;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import ark.dto.GeneratedFileDto;
import ark.dto.JobDto;
import ark.dto.PageResponse;
import ark.entity.JobRecord;
import ark.exception.GlobalExceptionHandler;
import ark.exception.PlainError;
import ark.repository.GeneratedFileRepository;
import ark.repository.JobRecordRepository;
import ark.service.access.BackgroundWork;
import ark.service.access.WorkGate;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Runs long work (generation, polling, asset upload) in the background. Live logs stay in memory while
 * a job runs; the final state + logs are persisted in the job table.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JobService implements BackgroundWork {
    private final JobRecordRepository jobRepository;
    private final GeneratedFileRepository fileRepository;
    private final FileLibraryService fileLibrary;
    private final WorkGate gate;

    private final Map<String, JobContext> running = new ConcurrentHashMap<>();
    private final ExecutorService pool = Executors.newFixedThreadPool(12);

    @FunctionalInterface
    public interface Work {
        void run(JobContext ctx) throws Exception;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void markInterruptedJobs() {
        int n = jobRepository.cancelInterrupted("Backend khởi động lại khi job đang chạy");
        if (n > 0) log.info("Marked {} interrupted job(s) as cancelled", n);
    }

    /** Việc tạo ảnh / video tốn tiền: lượt trước cùng loại, cùng nơi có thể đã tính tiền mà chưa có kết quả thì phải được đồng ý mới gửi. */
    public synchronized JobDto create(String type, String title, PaidAsk ask, Work work) {
        List<JobRecord> agreed = ask.agreed(type, jobRepository.findByTypeAndMaybePaidTrueAndStatusNotOrderByCreatedAtDesc(type, JobRecord.Status.RUNNING));
        agreed.forEach(r -> r.setMaybePaid(false));
        jobRepository.saveAll(agreed);
        JobRecord record = newRecord(type, title);
        record.setProvider(ask.via().name());
        record.setModel(ask.model());
        record.setPrompt(ask.prompt());
        jobRepository.save(record);
        return toDto(launch(record, work, false));
    }

    public JobDto start(String type, String title, Work work) {
        JobRecord record = newRecord(type, title);
        jobRepository.save(record);
        return toDto(launch(record, work, false));
    }

    /** Tải lại ảnh đã tạo xong của một lượt đã dừng; không gửi mới. */
    synchronized JobDto fetchAgain(String id, java.util.function.Function<JobRecord, Work> work) {
        JobRecord r = jobRepository.findById(id).orElseThrow(() -> new NoSuchElementException("Không có job " + id));
        if (running.containsKey(id)) return get(id);
        if (!r.hasLinks()) throw new IllegalStateException("Lượt này không còn ảnh nào chờ tải về");
        return toDto(launch(r, work.apply(r), true));
    }

    private static JobRecord newRecord(String type, String title) {
        JobRecord record = new JobRecord();
        record.setId(UUID.randomUUID().toString().substring(0, 8));
        record.setType(type);
        record.setTitle(title);
        record.setStatus(JobRecord.Status.RUNNING);
        record.setCreatedAt(Instant.now());
        return record;
    }

    private JobContext launch(JobRecord record, Work work, boolean again) {
        JobContext ctx = new JobContext(record.getId(), record.getType(), record.getTitle(), record.getCreatedAt(), gate,
                (task, maybePaid, links) -> saveSent(record.getId(), task, maybePaid, links));
        if (again) ctx.restore(record.getTaskId(), fileIds(record), record.hasLinks() ? List.of(record.getLinks().split("\n")) : List.of());
        running.put(ctx.getId(), ctx);
        pool.submit(() -> execute(ctx, work));
        return ctx;
    }

    private void saveSent(String id, String task, boolean maybePaid, List<String> links) {
        jobRepository.findById(id).ifPresent(r -> {
            r.setTaskId(task);
            r.setMaybePaid(maybePaid);
            r.setLinks(String.join("\n", links));
            jobRepository.save(r);
        });
    }

    /** Job tạo video đã gửi (có mã việc) mà app dừng giữa chừng. */
    List<JobRecord> interruptedVideos() {
        return jobRepository.findByStatusAndTypeAndTaskIdNotNull(JobRecord.Status.RUNNING, JobRecord.VIDEO).stream()
                .filter(r -> !running.containsKey(r.getId())).toList();
    }

    /** Chạy tiếp một job cũ bằng việc mới (chỉ theo dõi + tải về). */
    void resume(JobRecord listed, Work follow) {
        // job có thể vừa xong sau khi danh sách được đọc: bản ghi được lưu TRƯỚC khi rời `running` nên hỏi theo đúng thứ tự này
        if (running.containsKey(listed.getId())) return;
        JobRecord record = jobRepository.findById(listed.getId()).orElse(null);
        if (record == null || record.getStatus() != JobRecord.Status.RUNNING) return;
        JobContext ctx = launch(record, follow, true);
        ctx.log("Mở lại job đang dở.");
    }

    @Override
    public int activeWork() {
        return running.size();
    }

    private void execute(JobContext ctx, Work work) {
        try {
            work.run(ctx);
            if (ctx.stoppedByApp() && (ctx.isAwaitingResult() || ctx.getFileIds().isEmpty())) throw new WorkGate.Stopped();
            ctx.setStatus(ctx.cancelledByUser() ? JobRecord.Status.CANCELLED : JobRecord.Status.SUCCEEDED);
            ctx.log(ctx.cancelledByUser() ? "Đã dừng." : "Hoàn thành.");
        } catch (InterruptedException e) { // giữ RUNNING nếu đã có mã việc → JobResumer lấy kết quả về khi app chạy lại
            boolean resumable = ctx.stoppedByApp() && JobRecord.VIDEO.equals(ctx.getType()) && ctx.isAwaitingResult();
            ctx.setStatus(resumable ? JobRecord.Status.RUNNING : JobRecord.Status.CANCELLED);
            ctx.setError(resumable ? null : "Đã dừng");
            ctx.log(resumable ? "App dừng việc nền – mở lại app sẽ lấy kết quả về, không gửi lại." : "Đã dừng.");
        } catch (Exception e) {
            if (keepFollowing(ctx, e)) return; // finally vẫn lưu bản ghi
            log.warn("Job {} lỗi", ctx.getId(), e);
            ctx.settled(e);
            ctx.setError(plain(ctx, e));
            ctx.setStatus(JobRecord.Status.FAILED);
            ctx.log("LỖI: " + ctx.getError());
        } finally {
            try {
                JobRecord r = jobRepository.findById(ctx.getId()).orElseThrow();
                r.setStatus(ctx.getStatus());
                r.setError(ctx.getError());
                r.setTaskId(ctx.getTaskId());
                r.setMaybePaid(ctx.isMaybePaid());
                r.setLinks(String.join("\n", ctx.getLinks()));
                r.setFileIds(ctx.getFileIds().stream().map(String::valueOf).collect(Collectors.joining(",")));
                r.setLogs(String.join("\n", ctx.logs()));
                r.setFinishedAt(ctx.getStatus() == JobRecord.Status.RUNNING ? null : Instant.now());
                jobRepository.save(r);
            } catch (Exception e) {
                log.error("Could not persist job {}", ctx.getId(), e);
            } finally {
                running.remove(ctx.getId());
            }
        }
    }

    private static String plain(JobContext ctx, Exception e) {
        String raw = GlobalExceptionHandler.describe(e);
        if (e instanceof ark.service.access.SubmitUncertain) return raw;
        if (!ctx.getLinks().isEmpty() && e instanceof ark.integration.byteplus.LinkExpired) {
            return "Ảnh đã tạo xong, đã tính tiền, nhưng link tải đã hết hạn. Xem ảnh ở trang của nhà cung cấp; tạo mới là trả thêm tiền.";
        }
        if (!ctx.getLinks().isEmpty()) return "Ảnh đã tạo xong, đã tính tiền, nhưng chưa tải được về máy. Bấm “Lấy lại ảnh” để tải, không gửi mới, không tốn thêm.";
        PlainError.Sent sent = ctx.isAwaitingResult() ? PlainError.Sent.YES : ctx.isMaybeSent() ? PlainError.Sent.MAYBE : PlainError.Sent.NO;
        PlainError.Text t = PlainError.of(raw, sent, JobRecord.VIDEO.equals(ctx.getType()) ? "video" : "ảnh", false);
        if (t != null) return t.line();
        return sent == PlainError.Sent.MAYBE ? raw + ". Chưa chắc bên kia đã nhận, có thể đã tính tiền. Xem lịch sử bên đó trước khi tạo lại." : raw;
    }

    /** Số lần một job đã gửi được theo dõi lại sau lỗi mạng (khoảng 10 phút). */
    private static final int FOLLOW_TRIES = 120;
    private final Map<String, Integer> follows = new ConcurrentHashMap<>();

    /** Video đã gửi mà mất mạng lúc chờ / tải: để RUNNING cho JobResumer lấy tiếp, không báo hỏng (người dùng sẽ gửi lại). */
    private boolean keepFollowing(JobContext ctx, Exception e) {
        boolean network = e instanceof java.io.IOException && !(e instanceof java.nio.file.FileSystemException)
                && !e.getClass().getName().startsWith("ark.");
        if (!network || ctx.cancelledByUser() || !JobRecord.VIDEO.equals(ctx.getType()) || !ctx.isAwaitingResult() || ctx.getTaskId() == null) return false;
        if (follows.merge(ctx.getId(), 1, Integer::sum) > FOLLOW_TRIES) return false;
        ctx.setStatus(JobRecord.Status.RUNNING);
        ctx.log("Mất kết nối khi lấy kết quả – video đã gửi, app tự lấy tiếp, không gửi lại.");
        return true;
    }

    /** Số job nền đang chạy. */
    public int runningCount() {
        return running.size();
    }

    public JobDto get(String id) {
        JobContext ctx = running.get(id);
        if (ctx != null) return toDto(ctx);
        return jobRepository.findById(id).map(r -> toDto(r, true))
                .orElseThrow(() -> new NoSuchElementException("Không có job " + id));
    }

    public PageResponse<JobDto> list(int page, int size) {
        Page<JobRecord> p = jobRepository.findAll(PageRequest.of(Math.max(page, 1) - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        List<JobDto> items = p.getContent().stream()
                .map(r -> running.containsKey(r.getId()) ? toDto(running.get(r.getId()), false) : toDto(r, false))
                .toList();
        return new PageResponse<>(items, p.getTotalElements(), page, size);
    }

    public JobDto cancel(String id) {
        JobContext ctx = running.get(id);
        if (ctx == null) throw new IllegalStateException("Job " + id + " không còn chạy");
        ctx.cancel();
        return toDto(ctx);
    }

    private JobDto toDto(JobContext c) {
        return toDto(c, true);
    }

    private JobDto toDto(JobContext c, boolean withLogs) {
        return JobDto.builder().id(c.getId()).type(c.getType()).title(c.getTitle()).status(c.getStatus())
                .taskId(c.getTaskId()).error(c.getError()).createdAt(c.getCreatedAt())
                .logs(withLogs ? c.logs() : null).files(files(c.getFileIds())).build();
    }

    private JobDto toDto(JobRecord r, boolean withLogs) {
        List<Long> ids = fileIds(r);
        return JobDto.builder().id(r.getId()).type(r.getType()).title(r.getTitle()).status(r.getStatus())
                .taskId(r.getTaskId()).error(r.getError()).createdAt(r.getCreatedAt()).finishedAt(r.getFinishedAt())
                .canFetch(r.hasLinks()).logs(withLogs && r.getLogs() != null ? List.of(r.getLogs().split("\n")) : null)
                .files(files(ids)).build();
    }

    private static List<Long> fileIds(JobRecord r) {
        return r.getFileIds() == null || r.getFileIds().isBlank() ? List.of()
                : Arrays.stream(r.getFileIds().split(",")).map(Long::valueOf).toList();
    }

    private List<GeneratedFileDto> files(List<Long> ids) {
        return ids.isEmpty() ? List.of() : fileLibrary.toDtos(fileRepository.findByIdIn(ids));
    }

    @PreDestroy
    void shutdown() {
        pool.shutdown(); // không ngắt luồng: ngắt lúc đang ghi có thể làm hỏng file H2 (AppStopper đã chờ việc dừng)
    }
}
