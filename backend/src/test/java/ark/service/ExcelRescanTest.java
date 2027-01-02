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
    @Autowired ScriptImportService importer;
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

    // ---------- mã, prompt, giây ----------

    private void sheet(String[]... rows) throws Exception {
        try (var wb = new XSSFWorkbook(); var os = Files.newOutputStream(root.resolve("v.xlsx"))) {
            var s = wb.createSheet("seedance");
            String[] head = {"STT", "Segment ID", "Thời lượng", "ID reference", "Prompt Seedance"};
            var r0 = s.createRow(0);
            for (int j = 0; j < 5; j++) r0.createCell(j).setCellValue(head[j]);
            for (int i = 0; i < rows.length; i++) {
                String[] v = {"" + (i + 1), rows[i][0], rows[i].length > 2 ? rows[i][2] : "5", "", rows[i][1]};
                var r = s.createRow(i + 1);
                for (int j = 0; j < 5; j++) r.createCell(j).setCellValue(v[j]);
            }
            wb.write(os);
        }
    }

    private static String[] row(String... cells) {
        return cells;
    }

    private ScriptClip by(String code) {
        return clips.findByProjectIdAndCode(pid, code).orElseThrow();
    }

    /** Clip đã xóa khỏi Excel: chạy hàng loạt không gửi nó, trừ khi chọn đích danh. */
    @Test
    void bulkRunsSkipClipsDroppedFromExcel() throws Exception {
        excel(5, "mot", "hai", "ba", "bon", "nam");
        folders.open(root.toString(), null);
        excel(5, "mot", "hai", "ba", "bon");
        folders.open(root.toString(), null);
        ScriptClip gone = by("EP01-S1-E");
        scripts.retryFailed(pid);
        assertEquals(Status.CANCELLED, by("EP01-S1-E").getStatus());
        assertEquals(Status.PENDING, by("EP01-S1-B").getStatus()); // còn mã: lấy về
        var byScene = new ark.dto.ScriptRunClipsRequest();
        byScene.setScenes(scripts.scenes(pid).stream().map(m -> (String) m.get("scene")).toList());
        scripts.runClips(pid, byScene);
        assertEquals(Status.CANCELLED, by("EP01-S1-E").getStatus());
        var byId = new ark.dto.ScriptRunClipsRequest();
        byId.setClipIds(List.of(gone.getId()));
        scripts.runClips(pid, byId);
        assertEquals(Status.PENDING, by("EP01-S1-E").getStatus());
    }

    /** Làm lại theo khoảng "1-3" cũng là chạy hàng loạt. */
    @Test
    void redoingARangeSkipsDroppedClips() throws Exception {
        clips.deleteAll();
        sheet(row("001", "mot"), row("002", "hai"), row("003", "ba"));
        folders.open(root.toString(), null);
        sheet(row("001", "mot"), row("003", "ba"));
        folders.open(root.toString(), null);
        var req = new ark.dto.ScriptRedoRequest();
        req.setCodes("1-3");
        scripts.redo(pid, req);
        assertEquals(Status.CANCELLED, by("002").getStatus());
        assertEquals(Status.PENDING, by("003").getStatus());
    }

    /** Khung sửa clip đang hiện "mot" / 5 giây, bấm Lưu và chạy: gửi đúng thế, không phải bản Excel chờ. */
    @Test
    void saveAndRunSendsWhatTheScreenShows() throws Exception {
        excel(12, "mot moi", "hai", "ba", "bon");
        folders.open(root.toString(), null);
        var req = new ark.dto.ScriptClipUpdateRequest();
        req.setPrompt("mot");
        req.setDuration(5);
        req.setRun(true);
        req.setPayAgain(true);
        scripts.updateClip(all().get(0).getId(), req);
        assertEquals("mot", all().get(0).getPrompt());
        assertEquals(5, all().get(0).getDuration());
        assertEquals(Status.PENDING, all().get(0).getStatus());
    }

    /** "Tạo lại" dùng bản Excel mới thì hộp hỏi phải cho thấy sẽ đổi gì. */
    @Test
    void makingAgainShowsWhatExcelChanges() throws Exception {
        excel(12, "mot moi", "hai", "ba", "bon");
        folders.open(root.toString(), null);
        var e = assertThrows(PayAgainException.class, () -> scripts.runClip(all().get(0).getId(), false));
        assertTrue(e.getMessage().contains("mot moi") && e.getMessage().contains("5s → 12s"), e.getMessage());
        ScriptClip a = all().get(0); // nhà cung cấp báo hỏng thật: không còn gì đã trả tiền, nhưng bản gửi vẫn khác màn hình
        a.setSendingAt(null);
        clips.save(a);
        assertThrows(PayAgainException.class, () -> scripts.runClip(a.getId(), false));
        scripts.retryFailed(pid); // chạy lại hàng loạt: gửi đúng bản đang hiện
        assertEquals("mot", all().get(0).getPrompt());
    }

    /** Đổi mã clip trong Excel: việc đã trả tiền đi theo mã mới. */
    @Test
    void renamedClipsKeepWhatWasPaid() throws Exception {
        paid(3, Status.SUCCEEDED, "cgt-4", false);
        sheet(row("EP02-A", "mot"), row("EP02-B", "hai"), row("EP02-C", "ba"), row("EP02-D", "bon"));
        try (var in = Files.newInputStream(root.resolve("v.xlsx"))) {
            importer.importExcel(in, "v.xlsx", pid, null);
        }
        assertEquals(List.of("EP02-A", "EP02-B", "EP02-C", "EP02-D"), all().stream().map(ScriptClip::getCode).toList());
        assertTrue(by("EP02-A").maybeSent());
        assertEquals("cgt-2", by("EP02-B").getTaskId());
        assertEquals("cgt-4", by("EP02-D").getTaskId());
        scripts.start(pid);
    }

    /** Hai clip y hệt nhau cùng đổi mã: không đoán, hỏi trước khi gửi. */
    @Test
    void identicalRenamedClipsAreAskedAbout() throws Exception {
        sheet(row("EP01-S1-A", "giong"), row("EP01-S1-B", "giong"));
        clips.deleteAll();
        folders.open(root.toString(), null);
        paid(0, Status.SUCCEEDED, "cgt-1", false);
        paid(1, Status.FAILED, "cgt-2", false);
        sheet(row("EP02-A", "giong"), row("EP02-B", "giong"));
        var r = folders.open(root.toString(), null);
        assertEquals(4, all().size());
        assertTrue(r.imported().warnings().stream().anyMatch(w -> w.contains("EP01-S1-A") && w.contains("trả tiền")), r.imported().warnings().toString());
        var e = assertThrows(PayAgainException.class, () -> scripts.start(pid));
        assertTrue(e.getMessage().contains("EP02-A") && e.getMessage().contains("EP01-S1-A"), e.getMessage());
        assertThrows(PayAgainException.class, () -> scripts.runClip(by("EP02-A").getId(), false));
    }

    /** Lời báo và lượt chạy hàng loạt khác cũng không lọt clip giống hệt. */
    @Test
    void twinsAreAskedOnEveryPath() {
        ScriptClip a = all().get(0);
        a.setStatus(Status.PENDING);
        a.setSendingAt(null);
        a.setTaskId(null);
        a.setTwinOf("EP00-X");
        clips.save(a);
        var byId = new ark.dto.ScriptRunClipsRequest();
        byId.setClipIds(List.of(a.getId()));
        assertThrows(PayAgainException.class, () -> scripts.runClips(pid, byId));
        byId.setPayAgain(true);
        scripts.runClips(pid, byId);
        assertNull(all().get(0).getTwinOf());
    }

    /** Clip đã có video: nhập lại Excel (cùng file hay đã đổi prompt) không đưa về hàng chờ. */
    @Test
    void finishedClipsStayFinished() throws Exception {
        paid(1, Status.SUCCEEDED, "cgt-2", false);
        excel(5, "mot", "hai moi", "ba", "bon");
        try (var in = Files.newInputStream(root.resolve("v.xlsx"))) {
            importer.importExcel(in, "v.xlsx", pid, null);
        }
        ScriptClip b = all().get(1);
        assertEquals(Status.SUCCEEDED, b.getStatus());
        assertEquals("hai", b.getPrompt()); // video đang có làm từ prompt này
        assertEquals("hai moi", b.getExcelPrompt());
        assertThrows(PayAgainException.class, () -> scripts.runClip(b.getId(), false));
    }
}
