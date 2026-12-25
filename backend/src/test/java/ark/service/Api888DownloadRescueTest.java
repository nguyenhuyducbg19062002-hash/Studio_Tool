package ark.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ark.entity.ScriptClip;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Api888DownloadRescueTest {

    @Test
    void readsLatestTaskPerClipFromLogs(@TempDir Path dir) throws Exception {
        Path gz = dir.resolve("studio-tool.log.2026-12-24.0.gz");
        try (OutputStream o = new GZIPOutputStream(Files.newOutputStream(gz))) {
            o.write(("2026-12-24T10:00:00.000+07:00  INFO 1 --- [t] ark.service.ScriptRunner : Clip 498 (EP03-S1-B): gửi task 888API task_old model QH-D-HappyWan\n")
                    .getBytes(StandardCharsets.UTF_8));
        }
        Path cur = dir.resolve("studio-tool.log");
        Files.writeString(cur, "2026-12-25T16:03:00.000+07:00  INFO 1 --- [t] ark.service.ClipRunnerApi888 : Clip 498 (EP03-S1-B): gửi task 888API "
                + "task_PETNvzTXjXJUzWdsndHPpRRe4zZLdaWV model QH-D-HappyWan bằng tài khoản Tài khoản 1\n"
                + "2026-12-25T16:04:00.000+07:00  INFO 1 --- [t] ark.service.ClipRunnerApi888 : Clip 7 (A (1)): gửi task 888API task_b model m\n"
                + "rác không liên quan\n", StandardCharsets.UTF_8);
        Map<Long, String[]> m = Api888DownloadRescue.readSentTasks(List.of(gz, cur));
        assertArrayEquals(new String[] {"task_PETNvzTXjXJUzWdsndHPpRRe4zZLdaWV", "Tài khoản 1"}, m.get(498L));
        assertEquals("task_b", m.get(7L)[0]);
        assertEquals(null, m.get(7L)[1]);
    }

    @Test
    void onlyDownloadFailuresAreRescued() {
        ScriptClip c = new ScriptClip();
        c.setStatus(ScriptClip.Status.FAILED);
        c.setError("URI with undefined scheme");
        assertTrue(Api888DownloadRescue.lostDownload(c));
        c.setError("Hết 3 lần thử: 888API đã tạo xong video (task t) nhưng tải về lỗi: 500");
        assertFalse(Api888DownloadRescue.lostDownload(c)); // không còn taskId → không biết task nào
        c.setTaskId("888:a1:t");
        assertTrue(Api888DownloadRescue.lostDownload(c));
        c.setError("888API báo lỗi: content policy");
        assertFalse(Api888DownloadRescue.lostDownload(c));
        c.setError("URI with undefined scheme");
        c.setStatus(ScriptClip.Status.SUCCEEDED);
        assertFalse(Api888DownloadRescue.lostDownload(c));
    }
}
