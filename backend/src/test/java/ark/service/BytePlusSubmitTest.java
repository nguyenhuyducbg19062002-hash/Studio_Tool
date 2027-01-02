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
    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptClipRepository clips;

    @BeforeEach
    void setUp() {
        gate.open();
        config.setBaseUrl(ARK.url());
        config.setApiKey("khoa-gia");
        config.setOutputDir(java.nio.file.Path.of("target", "test-data", "output").toAbsolutePath().toString());
        config.setString("upscale_enabled", "false");
        ARK.calls.clear();
        ARK.submitStatus = ARK.pollStatus = 200;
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
        assertTrue(p.getPausedReason().contains("Không chắc BytePlus đã nhận"), p.getPausedReason());
        assertEquals(ScriptClip.Status.PENDING, now(c).getStatus());
        assertEquals(0, now(c).getAttempt());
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
}
