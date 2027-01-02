package ark.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import ark.entity.GeneratedFile;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.integration.byteplus.Json;
import ark.integration.byteplus.SavedOutput;
import ark.integration.vipprompt.VippromptClient;
import ark.integration.vipprompt.VippromptException;
import ark.service.vipprompt.VippromptCatalog;
import ark.service.vipprompt.VippromptService;

/**
 * Chạy clip bằng video của Vipprompt / 狼帧 (vipprompt.cn). Mã task (X-LF-Task-ID) do app tạo và lưu vào clip TRƯỚC khi gửi:
 * mất kết nối / 5xx lúc gửi thì lần chạy sau hỏi đúng mã đó (tài liệu mục 6.1) – Vipprompt không thấy task mới gửi lại,
 * không trả tiền 2 lần.
 */
@lombok.extern.slf4j.Slf4j
final class ClipRunnerVipprompt {
    private final ScriptRunner sr;

    ClipRunnerVipprompt(ScriptRunner sr) {
        this.sr = sr;
    }

    void runVipprompt(ScriptClip clip, ScriptProject project, Consumer<String> say) throws Exception {
        Long clipId = clip.getId();
        VippromptClient client = sr.vipprompt.client();
        String taskId;
        String modelId = project.getVippromptModel();
        // Lần gửi trước không rõ kết quả: Vipprompt chưa có task thì gửi lại đúng mã đó (trùng mã trả 409, không tính tiền 2 lần)
        boolean again = clip.getTaskId() != null && clip.getSendingAt() != null && !received(client, clipId, clip.getTaskId());
        if (clip.getTaskId() == null || again) {
            VippromptCatalog.VideoModel m = VippromptCatalog.video(modelId);
            if (m == null) {
                throw new IllegalArgumentException("Vipprompt không còn model " + modelId + " (hoặc chưa tải được danh mục model) – chọn model khác trong Cấu hình chạy");
            }
            String res = VippromptService.resolution(m, project.getVippromptResolution());
            List<String> codes = clip.refList();
            if (m.maxImages() > 0 && codes.size() > m.maxImages()) {
                throw new IllegalArgumentException(m.id() + " chỉ nhận tối đa " + m.maxImages() + " ảnh, clip có " + codes.size()
                        + " ảnh – đổi model Vipprompt trong Cấu hình chạy");
            }
            if (!codes.isEmpty() && !VippromptService.allowsReference(m, res)) {
                throw new IllegalArgumentException(m.id() + " ở " + res + " không nhận ảnh tham chiếu – đổi độ phân giải / model Vipprompt");
            }
            List<String> images = new ArrayList<>();
            for (Path p : refPaths(clip, project)) images.add(sr.vipprompt.uploadImage(p, say));
            Map<String, Object> body = VippromptService.videoBody(m, clip.getPrompt(), clip.getDuration(), project.getRatio(), res, images);
            taskId = again ? clip.getTaskId().substring(VippromptService.TASK_PREFIX.length()) : VippromptService.newTaskId("clip" + clipId);
            String t = VippromptService.TASK_PREFIX + taskId;
            say.accept("Đang gửi task lên Vipprompt (" + m.id() + ", " + body.get("resolution") + ", " + body.get("duration") + "s)…");
            Map<String, Object> r = sr.gate.send(() -> {
                sr.updateClip(clipId, c -> { // lưu mã trước khi gửi (xem chú thích lớp)
                    c.setTaskId(t);
                    c.setSentVia("Vipprompt · " + m.id());
                    c.setSendingAt(java.time.Instant.now());
                });
                Map<String, Object> sent;
                try {
                    sent = client.createVideo(body, t.substring(VippromptService.TASK_PREFIX.length()));
                } catch (VippromptException e) {
                    if (e.status() >= 500) throw new IOException("Vipprompt lỗi máy chủ khi gửi (" + e.getMessage() + ")", e);
                    if (e.status() != 409) { // từ chối rõ ràng: task không được tạo
                        sr.updateClip(clipId, c -> {
                            c.setTaskId(null);
                            c.setSendingAt(null);
                        });
                        throw e;
                    }
                    sent = Map.of(); // trùng mã: task đã được nhận ở lần gửi trước → theo dõi
                }
                sr.updateClip(clipId, c -> c.setSendingAt(null));
                return sent;
            });
            String got = Json.str(r, "id");
            if (got != null && !got.isBlank() && !got.equals(taskId)) {
                String t2 = VippromptService.TASK_PREFIX + got;
                sr.updateClip(clipId, c -> c.setTaskId(t2));
                taskId = got;
            }
            Object cost = r.get("reservedCost");
            log.info("Clip {} ({}): gửi task Vipprompt {} model {}{}", clipId, clip.getCode(), taskId, m.id(), cost != null ? " giữ " + cost + " 积分" : "");
        } else {
            taskId = clip.getTaskId().substring(VippromptService.TASK_PREFIX.length());
            say.accept("Theo dõi tiếp task Vipprompt " + taskId);
        }
        VippromptService.VideoDone done;
        try {
            done = sr.vipprompt.await(client, taskId, say, () -> sr.halted(clipId));
        } catch (VippromptService.VideoFailed e) {
            throw new ScriptRunner.TaskFailed("VippromptFailed", e.getMessage());
        }
        if (done == null) {
            sr.throwIfStopped(clipId);
            sr.finish(clipId, ScriptClip.Status.CANCELLED, "Đã dừng theo dõi – Vipprompt không có lệnh huỷ nên task " + taskId + " vẫn chạy", false);
            return;
        }
        Path target = sr.freeTarget(project, clip, "mp4");
        say.accept("Đang tải video từ Vipprompt…");
        client.download(done.url(), target);
        GeneratedFile f = sr.fileLibrary.recordFor(project.getId(), new SavedOutput(target, null), "vp-" + modelId, clip.getPrompt(),
                VippromptService.TASK_PREFIX + taskId);
        sr.updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.SUCCEEDED);
            c.setFileId(f.getId());
            c.setError(null);
            c.setFinishedAt(Instant.now());
        });
    }

    private boolean received(VippromptClient client, Long clipId, String stored) throws Exception {
        try {
            client.video(stored.substring(VippromptService.TASK_PREFIX.length()));
        } catch (VippromptException e) {
            if (e.status() == 404) return false;
            throw e;
        }
        sr.updateClip(clipId, c -> c.setSendingAt(null));
        return true;
    }

    /** File ảnh trên máy theo đúng thứ tự mã ảnh của clip (Ảnh 1, 2…). */
    private List<Path> refPaths(ScriptClip clip, ScriptProject project) throws IOException {
        Map<String, ScriptReference> refs = sr.references.findByProjectIdOrderByKindAscCodeAsc(project.getId()).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        List<Path> out = new ArrayList<>();
        for (String code : clip.refList()) {
            ScriptReference r = refs.get(code);
            if (r == null || r.getFileId() == null) throw new IllegalArgumentException("Chưa gán ảnh cho mã " + code);
            GeneratedFile f = sr.fileLibrary.get(r.getFileId());
            Path path = sr.fileLibrary.pathOf(f);
            if (!Files.isRegularFile(path)) throw new IllegalArgumentException("Ảnh của mã " + code + " (" + f.getName() + ") không còn trên máy");
            if (Files.size(path) > ScriptRunner.MAX_IMAGE_BYTES) throw new IllegalArgumentException("Ảnh " + f.getName() + " của mã " + code + " > 30 MB");
            out.add(path);
        }
        return out;
    }
}
