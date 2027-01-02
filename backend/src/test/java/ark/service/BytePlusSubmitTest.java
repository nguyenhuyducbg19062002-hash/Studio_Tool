package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import ark.config.Config;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;

/** 02/01/2027: BytePlus lỗi máy chủ lúc GỬI clip thì có thể đã nhận và tính tiền → không tự gửi lại; lúc chỉ HỎI thì thử lại. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:byteplus-submit;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
class BytePlusSubmitTest {
    static final FakeArkServer ARK = start();

    static FakeArkServer start() {
        try {
            return new FakeArkServer(0);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Autowired org.springframework.context.ApplicationContext ctx;
    @Autowired ark.service.access.WorkGate gate;
    @Autowired Config config;
    @org.springframework.boot.test.mock.mockito.MockBean ark.service.access.NetworkProbe probe;
    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptClipRepository clips;
    @Autowired ScriptService scripts;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        gate.open();
        config.setBaseUrl(ARK.url());
        config.setApiKey("khoa-gia");
        config.setOutputDir(java.nio.file.Path.of("target", "test-data", "output").toAbsolutePath().toString());
        config.setString("upscale_enabled", "false");
        ARK.calls.clear();
        ARK.submitStatus = ARK.pollStatus = ARK.downloadStatus = 200;
        ARK.done = false;
    }

    @AfterEach
    void pauseAll() {
        projects.deleteAll();
    }

    @AfterAll
    static void stop() {
        ARK.close();
    }

    private ScriptClip clip() throws Exception {
        return clips.findByProjectIdOrderBySeq(ScriptFixtures.runningProject(ctx, 1).getId()).get(0);
    }

    private ScriptClip now(ScriptClip c) {
        return clips.findById(c.getId()).orElseThrow();
    }

    private static void waitFor(BooleanSupplier ok, int seconds) throws InterruptedException {
        for (int i = 0; i < seconds * 5 && !ok.getAsBoolean(); i++) Thread.sleep(200);
    }

    @Test
    void serverErrorWhileSubmittingIsNotSentAgain() throws Exception {
        ARK.submitStatus = 500;
        ScriptClip c = clip();
        waitFor(() -> projects.findById(c.getProjectId()).orElseThrow().getStatus() == ScriptProject.Status.PAUSED, 20);
        Thread.sleep(4000); // vài nhịp điều phối nữa
        assertEquals(1, ARK.submits());
        ScriptProject p = projects.findById(c.getProjectId()).orElseThrow();
        assertEquals(ScriptProject.Status.PAUSED, p.getStatus());
        assertTrue(p.getPausedReason().contains("Chưa chắc BytePlus đã nhận"), p.getPausedReason());
        assertEquals(ScriptClip.Status.FAILED, now(c).getStatus());
        assertTrue(now(c).maybeSent());
        scripts.start(c.getProjectId()); // "Chạy tất cả clip" không được đụng tới
        Thread.sleep(4000);
        assertEquals(1, ARK.submits());
    }

    @Test
    void serverErrorWhilePollingKeepsFollowingTheSameTask() throws Exception {
        ARK.pollStatus = 503;
        ScriptClip c = clip();
        waitFor(() -> ARK.calls.stream().anyMatch(s -> s.startsWith("GET")), 20);
        ARK.pollStatus = 200;
        ARK.done = true;
        waitFor(() -> now(c).getStatus() == ScriptClip.Status.SUCCEEDED, 40);
        assertEquals(ScriptClip.Status.SUCCEEDED, now(c).getStatus(), now(c).getError());
        assertEquals(1, ARK.submits());
    }

    /** Clip lỗi nhưng đã trả tiền và có mã: "Chạy lại clip lỗi" chỉ tải tiếp, "Tạo lại" mới gửi mới. */
    @Test
    void retryingAFailedClipThatWasAlreadySentOnlyFetchesIt() throws Exception {
        ARK.done = true;
        ARK.downloadStatus = 500;
        ScriptClip c = clip();
        waitFor(() -> now(c).getStatus() == ScriptClip.Status.FAILED, 120);
        assertEquals(ScriptClip.Status.FAILED, now(c).getStatus());
        assertEquals("cgt-gia-1", now(c).getTaskId());
        ARK.downloadStatus = 200;
        scripts.retryFailed(c.getProjectId());
        waitFor(() -> now(c).getStatus() == ScriptClip.Status.SUCCEEDED, 20);
        assertEquals(ScriptClip.Status.SUCCEEDED, now(c).getStatus(), now(c).getError());
        assertEquals(1, ARK.submits());

        scripts.runClip(c.getId(), true);
        waitFor(() -> ARK.submits() == 2, 20);
        assertEquals(2, ARK.submits(), "Tạo lại = gửi mới");
    }

    /** Chọn clip lỗi để chạy cũng chỉ theo dõi tiếp; clip không chắc đã gửi thì bỏ qua, chỉ "Tạo lại" mới gửi mới. */
    @Test
    void clipsThatMayHaveBeenSentAreNeverRetriedInBulk() throws Exception {
        gate.close();
        ScriptClip c = clip();
        c.setStatus(ScriptClip.Status.FAILED);
        c.setSendingAt(java.time.Instant.now());
        c.setError("Không chắc");
        clips.save(c);
        gate.open();
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> scripts.retryFailed(c.getProjectId()));
        ark.dto.ScriptRunClipsRequest q = new ark.dto.ScriptRunClipsRequest();
        q.setClipIds(java.util.List.of(c.getId()));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> scripts.runClips(c.getProjectId(), q));
        Thread.sleep(3000);
        assertEquals(0, ARK.submits());
        ARK.done = true;
        scripts.runClip(c.getId(), true);
        waitFor(() -> now(c).getStatus() == ScriptClip.Status.SUCCEEDED, 20);
        assertEquals(1, ARK.submits());
        org.junit.jupiter.api.Assertions.assertNull(now(c).getSendingAt());
    }

    /** Đã có mã việc mà cơ sở dữ liệu không nhận: không gửi lại, mã việc phải còn trong lỗi của clip (và log). */
    @Test
    void taskThatCannotBeSavedIsNotSentAgain() throws Exception {
        gate.close();
        ScriptClip c = clip();
        jdbc.execute("alter table script_clip add constraint thu_luu check (task_id is null or task_id not like 'cgt-gia-%') nocheck");
        try {
            gate.open();
            waitFor(() -> now(c).getStatus() == ScriptClip.Status.FAILED || ARK.submits() > 1, 40);
            Thread.sleep(3000);
            assertEquals(1, ARK.submits());
            assertTrue(now(c).maybeSent());
            assertTrue(now(c).getError().contains("cgt-gia-1"), now(c).getError());
        } finally {
            jdbc.execute("alter table script_clip drop constraint thu_luu");
        }
    }

    /** Lưu hỏng thoáng qua thì thử lại là được. */
    @Test
    void savingTheTaskIsRetried() throws Exception {
        gate.close();
        ScriptClip c = clip();
        jdbc.execute("alter table script_clip add constraint thu_luu check (task_id is null or task_id not like 'cgt-gia-%') nocheck");
        gate.open();
        waitFor(() -> ARK.submits() == 1, 20);
        Thread.sleep(700);
        jdbc.execute("alter table script_clip drop constraint thu_luu");
        ARK.done = true;
        waitFor(() -> now(c).getStatus() == ScriptClip.Status.SUCCEEDED, 30);
        assertEquals(ScriptClip.Status.SUCCEEDED, now(c).getStatus(), now(c).getError());
        assertEquals(1, ARK.submits());
    }

    /** Chưa nối được tới nhà cung cấp = chắc chắn chưa gửi: cả hàng đứng chờ, có mạng thì tự chạy tiếp, không trừ lần thử. */
    @Test
    void clipsWaitForTheNetworkInsteadOfFailing() throws Exception {
        int port;
        try (java.net.ServerSocket free = new java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
            port = free.getLocalPort();
        }
        config.setBaseUrl("http://127.0.0.1:" + port);
        org.mockito.Mockito.when(probe.online()).thenReturn(false);
        gate.close();
        ScriptProject p = ScriptFixtures.runningProject(ctx, 4);
        gate.open();
        Thread.sleep(20_000);
        for (ScriptClip c : clips.findByProjectIdOrderBySeq(p.getId())) {
            assertEquals(ScriptClip.Status.PENDING, c.getStatus(), c.getError());
            assertEquals(0, c.getAttempt());
        }
        assertEquals(ScriptProject.Status.RUNNING, projects.findById(p.getId()).orElseThrow().getStatus());
        config.setBaseUrl(ARK.url());
        ARK.done = true;
        waitFor(() -> clips.countByProjectIdAndStatus(p.getId(), ScriptClip.Status.SUCCEEDED) == 4, 60);
        assertEquals(4, clips.countByProjectIdAndStatus(p.getId(), ScriptClip.Status.SUCCEEDED));
        assertEquals(4, ARK.submits());
    }
}
