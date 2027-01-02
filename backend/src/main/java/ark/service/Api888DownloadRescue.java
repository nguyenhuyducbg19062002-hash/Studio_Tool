package ark.service;

import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/**
 * Cứu video 888API ĐÃ TẠO XONG (đã tính tiền) mà app tải về lỗi – không gửi task mới.
 * <p>
 * 25/12/2026 888API đổi {@code url} sang link tương đối → bản ≤2.1.60 lỗi "URI with undefined scheme" và XOÁ taskId của clip.
 * Khi app khởi động: clip Lỗi có dấu hiệu đó → tìm taskId trong log ("Clip N (...): gửi task 888API task_x ... bằng tài khoản T"),
 * tải /v1/videos/{task}/content về rồi đánh dấu Thành công. Clip bản mới tải lỗi hết lượt (còn giữ taskId) cũng được tải lại.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Api888DownloadRescue {
    static final Pattern SENT = Pattern.compile("Clip (\\d+) \\(.*?\\): gửi task 888API (\\S+) model \\S+(?: bằng tài khoản (.+?))?\\s*$");

    private final ScriptRunner sr;

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(15_000); // để app mở xong, không tranh luồng lúc khởi động
                while (!sr.gate.running()) Thread.sleep(2_000); // chưa đăng nhập thì chưa làm gì
                rescue();
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                log.warn("Tải lại video 888API đã tạo lỗi: {}", e.toString());
            }
        }, "api888-rescue");
        t.setDaemon(true);
        t.start();
    }

    /** Clip lỗi vì TẢI VỀ hỏng (task 888API đã xong), không phải vì tạo video hỏng. */
    static boolean lostDownload(ScriptClip c) {
        String e = c.getError();
        if (c.getStatus() != ScriptClip.Status.FAILED || e == null) return false;
        if (e.contains("URI with undefined scheme")) return true;
        return c.getTaskId() != null && c.getTaskId().startsWith(ScriptRunner.API888_PREFIX) && e.contains("đã tạo xong video")
                && e.contains("tải về lỗi");
    }

    /** @return số clip đã tải lại được */
    public int rescue() throws InterruptedException {
        List<ScriptClip> lost = sr.clips.findByStatus(ScriptClip.Status.FAILED).stream().filter(Api888DownloadRescue::lostDownload).toList();
        if (lost.isEmpty()) return 0;
        Map<Long, String[]> sent = readSentTasks(logFiles());
        log.info("Tải lại video 888API đã tạo: {} clip lỗi tải về, {} task 888API trong log", lost.size(), sent.size());
        int ok = 0;
        for (ScriptClip clip : lost) {
            String taskId;
            String accountId = null;
            String accountName = null;
            if (clip.getTaskId() != null && clip.getTaskId().startsWith(ScriptRunner.API888_PREFIX)) {
                String[] ref = ClipRunnerApi888.parseApi888TaskRef(clip.getTaskId());
                accountId = ref[0];
                taskId = ref[1];
            } else {
                String[] s = sent.get(clip.getId());
                if (s == null) {
                    log.warn("Clip {} ({}): không tìm thấy task 888API trong log – không tải lại được", clip.getId(), clip.getCode());
                    continue;
                }
                taskId = s[0];
                accountName = s[1];
            }
            ScriptProject project = sr.projects.findById(clip.getProjectId()).orElse(null);
            if (project == null) continue;
            if (rescueOne(clip, project, taskId, accountId, accountName)) ok++;
        }
        log.info("Tải lại video 888API đã tạo: xong {}/{} clip", ok, lost.size());
        return ok;
    }

    private boolean rescueOne(ScriptClip clip, ScriptProject project, String taskId, String accountId, String accountName)
            throws InterruptedException {
        List<String> ids = new ArrayList<>();
        if (accountId != null) ids.add(accountId);
        for (String id : sr.api888Pool.accountIdsPreferring(accountName)) if (!ids.contains(id)) ids.add(id);
        String modelId = Api888Service.model(project.getApi888Model()).id();
        Exception last = null;
        for (String id : ids) { // task chỉ tải được bằng key đã gửi → thử tài khoản ghi trong log trước, rồi các tài khoản khác
            ark.service.api888.Api888Pool.Lease lease = sr.api888Pool.attach(ark.service.api888.Api888Pool.Kind.VIDEO, id);
            try {
                sr.api888Part.saveDone(clip, project, modelId, taskId, lease.client(), null, m -> { });
                log.info("Clip {} ({}): đã tải lại video 888API task {} (không gửi task mới)", clip.getId(), clip.getCode(), taskId);
                return true;
            } catch (IOException e) {
                last = e;
            } finally {
                lease.release();
            }
        }
        String t = ids.isEmpty() ? ScriptRunner.API888_PREFIX + taskId : ClipRunnerApi888.api888TaskRef(ids.get(0), taskId);
        String why = last == null ? "chưa có tài khoản 888API" : last.getMessage();
        // giữ dấu "đã tạo xong video … tải về lỗi" + taskId → lần mở app sau tải lại tiếp
        sr.updateClip(clip.getId(), c -> {
            c.setTaskId(t);
            c.setError("888API đã tạo xong video (task " + taskId + ") nhưng tải về lỗi: " + why
                    + " – app sẽ tự tải lại khi mở lần sau, KHÔNG bấm Tạo lại (sẽ tính tiền lần 2)");
        });
        log.warn("Clip {} ({}): chưa tải lại được task 888API {}: {}", clip.getId(), clip.getCode(), taskId, why);
        return false;
    }

    /** Log hiện tại + các file log cũ (.gz) cùng thư mục, cũ trước mới sau. */
    static List<Path> logFiles() {
        String name = System.getProperty("logging.file.name");
        Path current = name != null && !name.isBlank() ? Path.of(name)
                : Path.of(System.getProperty("user.home"), ".studio-tool", "logs", "studio-tool.log");
        Path dir = current.getParent();
        List<Path> out = new ArrayList<>();
        if (dir != null && Files.isDirectory(dir)) {
            String base = current.getFileName().toString();
            try (Stream<Path> s = Files.list(dir)) {
                s.filter(p -> p.getFileName().toString().startsWith(base + ".") && p.getFileName().toString().endsWith(".gz"))
                        .sorted(Comparator.comparing(p -> p.getFileName().toString())).forEach(out::add);
            } catch (IOException ignored) {
                // không đọc được thư mục log: chỉ dùng log hiện tại
            }
        }
        if (Files.isRegularFile(current)) out.add(current);
        return out;
    }

    /** clipId → [taskId, tên tài khoản (null với log bản cũ)] của lần gửi GẦN NHẤT. */
    static Map<Long, String[]> readSentTasks(List<Path> files) {
        Map<Long, String[]> out = new HashMap<>();
        for (Path f : files) {
            try (InputStream raw = Files.newInputStream(f);
                 InputStream in = f.getFileName().toString().endsWith(".gz") ? new GZIPInputStream(raw) : raw;
                 BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (!line.contains("gửi task 888API")) continue;
                    Matcher m = SENT.matcher(line);
                    if (m.find()) out.put(Long.valueOf(m.group(1)), new String[] {m.group(2), m.group(3)});
                }
            } catch (IOException e) {
                log.warn("Không đọc được log {}: {}", f, e.toString());
            }
        }
        return out;
    }
}
