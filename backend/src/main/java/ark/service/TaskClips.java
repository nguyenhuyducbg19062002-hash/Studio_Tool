package ark.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.entity.GeneratedFile;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.integration.byteplus.ArkClient;
import ark.integration.byteplus.Json;
import ark.repository.GeneratedFileRepository;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import lombok.RequiredArgsConstructor;

/** Trang Task video: task BytePlus nào là của clip nào, và gắn lại task tìm thấy cho clip "chưa chắc đã gửi". */
@Service
@RequiredArgsConstructor
public class TaskClips {
    /** Task tạo cách lúc bắt đầu gửi clip không quá mức này thì đoán là của clip đó. */
    private static final Duration NEAR = Duration.ofMinutes(3);
    private static final String VIA = "BytePlus";
    /** Đầu tên file của video đã gỡ khỏi clip. */
    private static final String LOOSE = "task_";

    private final ScriptClipRepository clips;
    private final ScriptProjectRepository projects;
    private final GeneratedFileRepository files;
    private final ScriptService scripts;
    private final ScriptRunner runner;
    private final FileLibraryService fileLibrary;
    private final ark.repository.JobRecordRepository jobs;
    private final Config config;

    /** Thêm vào từng task: clip (đã gắn), prompt (nếu biết), maybeClips (clip chưa chắc đã gửi, gửi cách đó dưới 3 phút, gần nhất trước). */
    void describe(List<Map<String, Object>> tasks) {
        List<String> ids = tasks.stream().map(t -> Json.str(t, "id")).toList();
        Map<String, ScriptClip> owner = clips.findByTaskIdIn(ids).stream().collect(Collectors.toMap(ScriptClip::getTaskId, Function.identity(), (a, b) -> a));
        Map<String, GeneratedFile> made = files.findByTaskIdIn(ids).stream().collect(Collectors.toMap(GeneratedFile::getTaskId, Function.identity(), (a, b) -> a));
        List<ScriptClip> open = open();
        for (Map<String, Object> t : tasks) {
            String id = Json.str(t, "id");
            ScriptClip c = owner.get(id);
            if (c != null) {
                t.put("clip", view(c));
                continue;
            }
            if (made.containsKey(id) && !free(made.get(id))) {
                t.put("prompt", made.get(id).getPrompt());
                continue;
            }
            Long at = Json.lng(t, "created_at");
            if (at == null) continue;
            Instant created = Instant.ofEpochSecond(at);
            t.put("maybeClips", open.stream().filter(x -> Duration.between(x.getSendingAt(), created).abs().compareTo(NEAR) <= 0)
                    .sorted(java.util.Comparator.comparing(x -> Duration.between(x.getSendingAt(), created).abs())).map(this::view).toList());
        }
    }

    public List<Map<String, Object>> unclaimed() {
        return open().stream().map(this::view).toList();
    }

    /** Từng lượt một: hai lần gắn cùng lúc không được cùng lấy một task / một clip. */
    public synchronized void attach(String taskId, Long clipId) throws Exception {
        ScriptClip c = scripts.clip(clipId);
        if (!c.maybeSent() || !fromHere(c)) throw new IllegalStateException("Chỉ gắn được vào clip “Chưa chắc đã gửi” của BytePlus");
        List<ScriptClip> owner = clips.findByTaskIdIn(List.of(taskId));
        if (!owner.isEmpty()) throw new IllegalStateException("Task này đã là của clip " + owner.get(0).getCode());
        if (jobs.existsByTaskIdAndType(taskId, ark.entity.JobRecord.VIDEO) || !files.findByTaskIdIn(List.of(taskId)).stream().allMatch(this::free)) {
            throw new IllegalStateException("Task này đã là của video khác (trang Tạo video hoặc clip đã tạo lại), không phải clip đang chọn");
        }
        ArkClient.from(config).getVideoTask(taskId); // không có task này thì báo lỗi ngay, clip giữ nguyên
        scripts.attachTask(clipId, taskId);
    }

    /** Gỡ task gắn nhầm. Video đã tải về thì vẫn ở thư viện (đổi tên để không bị nhận lại thành video của clip). */
    public synchronized void detach(String taskId) throws Exception {
        ScriptClip c = clips.findByTaskIdIn(List.of(taskId)).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Task này chưa gắn vào clip nào"));
        if (c.getAttachedFrom() == null) throw new IllegalStateException("Task này do chính clip " + c.getCode() + " gửi, không phải gắn tay nên không gỡ");
        runner.requestCancel(c.getId());
        for (int i = 0; i < 100 && runner.isActive(c.getId()); i++) Thread.sleep(200);
        if (runner.isActive(c.getId())) throw new IllegalStateException("Clip " + c.getCode() + " đang tải video – đợi xong rồi gỡ");
        Long fileId = scripts.detachTask(c.getId(), taskId);
        if (fileId != null) fileLibrary.renameTo(fileId, LOOSE + taskId);
    }

    /** Xóa task là mất video: clip của nó phải lấy video về trước. */
    void requireFetched(String taskId) {
        clips.findByTaskIdIn(List.of(taskId)).stream().filter(ScriptClip::sentAndUnfinished).findFirst().ifPresent(c -> {
            throw new IllegalStateException("Video của clip " + c.getCode() + " chưa lấy về – về trang Kịch bản bấm “Lấy tiếp” trước khi xóa task");
        });
    }

    /** File tải từ trang Task video hoặc vừa gỡ khỏi clip: chưa phải của ai, task còn gắn được. */
    private boolean free(GeneratedFile f) {
        return f.getName().startsWith(LOOSE)
                || f.getJobId() != null && jobs.findById(f.getJobId()).map(j -> "download".equals(j.getType())).orElse(false);
    }

    private List<ScriptClip> open() {
        return clips.findByStatusAndTaskIdNullAndSendingAtNotNull(ScriptClip.Status.FAILED).stream().filter(TaskClips::fromHere).toList();
    }

    private static boolean fromHere(ScriptClip c) {
        return c.getSentVia() == null || c.getSentVia().startsWith(VIA);
    }

    private Map<String, Object> view(ScriptClip c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("code", c.getCode());
        m.put("projectId", c.getProjectId());
        m.put("project", projects.findById(c.getProjectId()).map(ScriptProject::getName).orElse(""));
        m.put("prompt", c.getPrompt().length() > 300 ? c.getPrompt().substring(0, 300) + "…" : c.getPrompt());
        m.put("duration", c.getDuration());
        m.put("sendingAt", c.getSendingAt());
        m.put("attached", c.getAttachedFrom() != null);
        return m;
    }
}
