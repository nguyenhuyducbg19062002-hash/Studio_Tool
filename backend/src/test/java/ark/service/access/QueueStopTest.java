package ark.service.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import ark.config.Config;
import ark.entity.JobRecord;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.repository.JobRecordRepository;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import ark.service.FakeArkServer;
import ark.service.ScriptFixtures;
import ark.service.ScriptImageRunner;
import ark.service.ScriptRunner;

/** Hàng chờ thật của app với BytePlus giả: cổng đóng thì không gửi, dừng giữa chừng giữ mã việc, mở lại không gửi trùng. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:queue-stop;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
class QueueStopTest {
    static final FakeArkServer ARK = start();

    static FakeArkServer start() {
        try {
            return new FakeArkServer(0);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Autowired ApplicationContext ctx;
    @Autowired Config config;
    @Autowired WorkGate gate;
    @Autowired AppStopper stopper;
    @Autowired ScriptRunner runner;
    @Autowired ScriptImageRunner imageRunner;
    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptClipRepository clips;
    @Autowired ScriptReferenceRepository references;
    @Autowired JobRecordRepository jobs;
    @Autowired ark.service.GenerationService generation;

    @BeforeEach
    void setUp() {
        gate.close();
        config.setBaseUrl(ARK.url());
        config.setApiKey("khoa-gia");
        config.setOutputDir(Path.of("target", "test-data", "output").toAbsolutePath().toString());
        config.setString("upscale_enabled", "false");
        ARK.calls.clear();
        ARK.done = false;
        ARK.submitDelayMs = 0;
    }

    @AfterEach
    void clean() throws Exception {
        gate.close();
        stopper.finishWork("dọn sau test");
        projects.deleteAll();
        clips.deleteAll();
        references.deleteAll();
        jobs.deleteAll();
    }

    @AfterAll
    static void stop() {
        ARK.close();
    }

    private static void waitFor(BooleanSupplier ok) throws InterruptedException {
        for (int i = 0; i < 150 && !ok.getAsBoolean(); i++) Thread.sleep(200);
        assertTrue(ok.getAsBoolean(), "quá 30 giây chưa đạt");
    }

    private List<ScriptClip> clipsOf(ScriptProject p) {
        return clips.findByProjectIdOrderBySeq(p.getId());
    }

    private void stopEverything() throws Exception {
        gate.close();
        stopper.finishWork("Mất quyền thử");
    }

    @Test
    void nothingIsSentBeforeSigningIn() throws Exception {
        ScriptProject p = ScriptFixtures.runningProject(ctx, 2);
        Thread.sleep(8000);
        assertEquals(0, ARK.submits());
        gate.open();
        waitFor(() -> ARK.submits() == 2);
        ARK.done = true;
        waitFor(() -> clipsOf(p).stream().allMatch(c -> c.getStatus() == ScriptClip.Status.SUCCEEDED));
    }

    @Test
    void stoppedClipsKeepTheirTaskAndAreNeverSentTwice() throws Exception {
        gate.open();
        ScriptProject p = ScriptFixtures.runningProject(ctx, 5); // 3 chạy song song, 2 chờ
        waitFor(() -> clipsOf(p).stream().filter(c -> c.getTaskId() != null).count() == 3);
        gate.drain(); // vừa bị thu quyền: hàng chờ vẫn chạy
        ARK.done = true;
        waitFor(() -> clipsOf(p).stream().filter(c -> c.getStatus() == ScriptClip.Status.SUCCEEDED).count() >= 2); // đủ 2 chỗ trống cho 2 clip chờ
        ARK.done = false;
        waitFor(() -> ARK.submits() == 5 && clipsOf(p).stream().allMatch(c -> c.getTaskId() != null));
        stopEverything();
        List<ScriptClip> left = clipsOf(p).stream().filter(c -> c.getStatus() != ScriptClip.Status.SUCCEEDED).toList();
        assertFalse(left.isEmpty());
        for (ScriptClip c : left) {
            assertEquals(ScriptClip.Status.PENDING, c.getStatus(), c.getError());
            assertNotNull(c.getTaskId());
        }
        ScriptProject paused = projects.findById(p.getId()).orElseThrow();
        assertEquals(ScriptProject.Status.PAUSED, paused.getStatus());
        assertEquals("Mất quyền thử", paused.getPausedReason());
        assertEquals(0, ARK.deletes(), "không được hủy việc đã trả tiền");

        gate.open();
        paused.setStatus(ScriptProject.Status.RUNNING);
        projects.save(paused);
        ARK.done = true;
        waitFor(() -> clipsOf(p).stream().allMatch(c -> c.getStatus() == ScriptClip.Status.SUCCEEDED));
        assertEquals(5, ARK.submits());
    }

    @Test
    void aClipBeingSentWhenTimeRunsOutGetsItsTaskSaved() throws Exception {
        gate.open();
        ARK.submitDelayMs = 4000;
        ScriptProject p = ScriptFixtures.runningProject(ctx, 1);
        waitFor(() -> ARK.submits() == 1);
        stopEverything();
        ScriptClip c = clipsOf(p).get(0);
        assertEquals("cgt-gia-1", c.getTaskId());
        assertEquals(ScriptClip.Status.PENDING, c.getStatus());
        assertEquals(0, runner.activeWork());
    }

    @Test
    void killedWhileSendingAsksThePersonInsteadOfSendingAgain() throws Exception {
        ScriptProject p = ScriptFixtures.runningProject(ctx, 2);
        ScriptClip sending = clipsOf(p).get(0), followed = clipsOf(p).get(1);
        sending.setStatus(ScriptClip.Status.GENERATING);
        sending.setSendingAt(java.time.Instant.now());
        clips.save(sending);
        followed.setStatus(ScriptClip.Status.GENERATING);
        followed.setTaskId("cgt-cu");
        clips.save(followed);
        ScriptReference img = references.findByProjectIdAndCode(p.getId(), "LOC-1").orElseThrow();
        img.setImageStatus(ScriptReference.ImageStatus.GENERATING);
        img.setSendingAt(java.time.Instant.now());
        references.save(img);
        runner.recover();
        imageRunner.recover();
        ScriptClip c = clips.findById(sending.getId()).orElseThrow();
        assertEquals(ScriptClip.Status.FAILED, c.getStatus());
        assertTrue(c.getError().contains("Chưa chắc"), c.getError());
        assertEquals(ScriptClip.Status.PENDING, clips.findById(followed.getId()).orElseThrow().getStatus());
        assertEquals("cgt-cu", clips.findById(followed.getId()).orElseThrow().getTaskId());
        assertEquals(ScriptReference.ImageStatus.FAILED, references.findById(img.getId()).orElseThrow().getImageStatus());
    }

    @Test
    void referenceImagesWaitForTheGateToo() throws Exception {
        ScriptProject p = ScriptFixtures.runningProject(ctx, 0);
        p.setStatus(ScriptProject.Status.PAUSED);
        projects.save(p);
        ScriptReference r = new ScriptReference();
        r.setProjectId(p.getId());
        r.setCode("LOC-2");
        r.setKind(ScriptReference.Kind.LOCATION);
        r.setImagePrompt("a quiet street");
        r.setImageStatus(ScriptReference.ImageStatus.PENDING);
        Long id = references.save(r).getId();
        Thread.sleep(8000);
        assertEquals(0, ARK.images());
        ARK.submitDelayMs = 3000;
        gate.open();
        waitFor(() -> ARK.images() == 1);
        stopEverything(); // ảnh đang tạo (đã trả tiền, không có mã việc) phải được chờ và lưu lại
        assertEquals(ScriptReference.ImageStatus.REVIEW, references.findById(id).orElseThrow().getImageStatus());
        assertEquals(1, ARK.images());
    }

    @Test
    void videoPageJobIsPickedUpAgainByItsTask() throws Exception {
        gate.open();
        ark.dto.VideoGenerationRequest q = new ark.dto.VideoGenerationRequest();
        q.setModel("dreamina-seedance-2-0-260128");
        q.setMode(ark.integration.byteplus.Models.VideoMode.TEXT);
        q.setPrompt("thử");
        q.setDuration(5);
        String id = generation.generateVideo(q).id();
        waitFor(() -> jobs.findById(id).orElseThrow().getTaskId() != null);
        stopEverything();
        JobRecord r = jobs.findById(id).orElseThrow();
        assertEquals("cgt-gia-1", r.getTaskId());
        ARK.done = true;
        gate.open();
        waitFor(() -> jobs.findById(id).orElseThrow().getStatus() == JobRecord.Status.SUCCEEDED);
        assertFalse(jobs.findById(id).orElseThrow().getFileIds().isBlank());
        assertEquals(1, ARK.submits());
    }
}
