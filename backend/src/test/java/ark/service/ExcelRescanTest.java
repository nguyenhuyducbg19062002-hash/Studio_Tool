package ark.service;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import ark.entity.ScriptClip;
import ark.entity.ScriptClip.Status;
import ark.exception.PayAgainException;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;

/** Sửa Excel rồi quét lại / mở lại dự án: clip đã trả tiền giữ nguyên mã việc và dấu, prompt mới chỉ áp khi người dùng chọn tạo lại. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:excel-rescan;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
class ExcelRescanTest {
    @Autowired ark.service.access.WorkGate gate;
    @Autowired ark.config.Config config;
    @Autowired ProjectFolderService folders;
    @Autowired ScriptService scripts;
    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptClipRepository clips;
    @TempDir(cleanup = org.junit.jupiter.api.io.CleanupMode.NEVER) Path root;
    Long pid;

    @BeforeEach
    void open() throws Exception {
        gate.close();
        config.setApiKey("khoa-gia");
        projects.deleteAll();
        clips.deleteAll();
        excel(5, "mot", "hai", "ba", "bon");
        folders.open(root.toString(), null);
        pid = projects.findAll().get(0).getId();
        paid(0, Status.FAILED, null, true);
        paid(1, Status.FAILED, "cgt-2", false);
        paid(2, Status.CANCELLED, "cgt-3", false);
        paid(3, Status.PENDING, "cgt-4", false);
    }

    private void excel(int seconds, String... prompts) throws Exception {
        try (var wb = new XSSFWorkbook(); var os = Files.newOutputStream(root.resolve("v.xlsx"))) {
            var s = wb.createSheet("seedance");
            String[] head = {"STT", "Segment ID", "Thời lượng", "ID reference", "Prompt Seedance"};
            var r0 = s.createRow(0);
            for (int j = 0; j < 5; j++) r0.createCell(j).setCellValue(head[j]);
            for (int i = 0; i < prompts.length; i++) {
                String[] v = {"" + (i + 1), "EP01-S1-" + (char) ('A' + i), "" + seconds, "", prompts[i]};
                var r = s.createRow(i + 1);
                for (int j = 0; j < 5; j++) r.createCell(j).setCellValue(v[j]);
            }
            wb.write(os);
        }
    }

    private List<ScriptClip> all() {
        return clips.findByProjectIdOrderBySeq(pid);
    }

    private void paid(int i, Status st, String task, boolean sending) {
        ScriptClip c = all().get(i);
        c.setStatus(st);
        c.setTaskId(task);
        c.setSendingAt(sending ? Instant.now() : null);
        c.setError("cũ");
        clips.save(c);
    }

    private void assertKept() {
        List<ScriptClip> l = all();
        assertTrue(l.get(0).maybeSent() && l.get(0).getStatus() == Status.FAILED, l.get(0).getStatus() + "");
        for (int i = 1; i < 4; i++) assertEquals("cgt-" + (i + 1), l.get(i).getTaskId());
        assertEquals(List.of(Status.FAILED, Status.FAILED, Status.CANCELLED, Status.PENDING), l.stream().map(ScriptClip::getStatus).toList());
    }

    @Test
    void changedExcelKeepsWhatWasPaid() throws Exception {
        excel(8, "mot moi", "hai moi", "ba moi", "bon moi");
        var r = folders.open(root.toString(), null);
        assertKept();
        ScriptClip a = all().get(0);
        assertEquals("mot", a.getPrompt());
        assertEquals("mot moi", a.getExcelPrompt());
        assertEquals(5, a.getDuration());
        assertEquals(4, r.imported().warnings().stream().filter(w -> w.contains("Tạo lại")).count(), r.imported().warnings().toString());

        assertThrows(PayAgainException.class, () -> scripts.runClip(a.getId(), false));
        scripts.runClip(a.getId(), true);
        ScriptClip now = all().get(0);
        assertEquals("mot moi", now.getPrompt());
        assertEquals(8, now.getDuration());
        assertNull(now.getExcelPrompt());
        assertFalse(now.maybeSent());

        scripts.retryFailed(pid); // lấy tiếp, không áp prompt mới
        assertEquals("cgt-2", all().get(1).getTaskId());
        assertEquals("hai", all().get(1).getPrompt());
    }

    @Test
    void excelPutBackForgetsTheOtherVersion() throws Exception {
        excel(8, "mot moi", "hai", "ba", "bon");
        folders.open(root.toString(), null);
        excel(5, "mot", "hai", "ba", "bon");
        folders.open(root.toString(), null);
        assertKept();
        scripts.runClip(all().get(0).getId(), true);
        assertEquals("mot", all().get(0).getPrompt());
        assertEquals(5, all().get(0).getDuration());
    }

    @Test
    void clipsDroppedFromExcelKeepWhatWasPaid() throws Exception {
        excel(5, "mot");
        folders.open(root.toString(), null);
        assertKept();
        assertEquals("cũ", all().get(1).getError());
    }
}
