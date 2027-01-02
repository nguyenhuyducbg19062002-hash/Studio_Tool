package ark.service;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ark.config.Config;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;

/** Gửi lại việc có thể đã trả tiền: backend từ chối tới khi người dùng xác nhận, không dựa vào giao diện. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:pay-again;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureMockMvc(addFilters = false)
class PayAgainTest {
    @Autowired org.springframework.context.ApplicationContext ctx;
    @Autowired MockMvc mvc;
    @Autowired ark.service.access.WorkGate gate;
    @Autowired Config config;
    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptClipRepository clips;
    @Autowired ScriptReferenceRepository references;
    @Autowired ScriptRunner runner;
    FakeArkServer ark;
    ScriptProject p;

    @BeforeEach
    void setUp() throws Exception {
        ark = new FakeArkServer(0);
        ark.done = true;
        config.setBaseUrl(ark.url());
        config.setApiKey("khoa-gia");
        config.setOutputDir(java.nio.file.Path.of("target", "test-data", "output").toAbsolutePath().toString());
        config.setString("upscale_enabled", "false");
        gate.close();
        p = ScriptFixtures.runningProject(ctx, 3);
        p.setStatus(ScriptProject.Status.PAUSED);
        projects.save(p);
        // 001 chưa chắc đã gửi, 002 đã gửi còn mã nhưng báo lỗi, 003 đã gửi đang chờ lấy về
        ScriptClip a = clip(0);
        a.setStatus(ScriptClip.Status.FAILED);
        a.setSendingAt(Instant.now());
        a.setSentVia("BytePlus · gia");
        clips.save(a);
        ScriptClip b = clip(1);
        b.setStatus(ScriptClip.Status.FAILED);
        b.setTaskId("cgt-cu-2");
        clips.save(b);
        ScriptClip c = clip(2);
        c.setTaskId("cgt-cu-3");
        clips.save(c);
    }

    @AfterEach
    void stop() {
        gate.close();
        projects.deleteAll();
        ark.close();
    }

    private ScriptClip clip(int i) {
        return clips.findByProjectIdOrderBySeq(p.getId()).get(i);
    }

    private ResultActions send(MockHttpServletRequestBuilder r, String body) throws Exception {
        return mvc.perform(r.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static void waitFor(BooleanSupplier ok, int seconds) throws InterruptedException {
        for (int i = 0; i < seconds * 5 && !ok.getAsBoolean(); i++) Thread.sleep(200);
    }

    @Test
    void everyWayOfSendingAgainAsksFirst() throws Exception {
        String base = "/api/v1/script-projects/" + p.getId();
        send(post(base + "/redo"), "{\"codes\":\"001-003\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MAYBE_PAID")).andExpect(jsonPath("$.error", containsString("3 clip")));
        for (int i = 0; i < 2; i++) {
            String one = "/api/v1/script-clips/" + clip(i).getId();
            send(post(one + "/run"), "").andExpect(status().isConflict());
            send(put(one), "{\"prompt\":\"moi\",\"run\":true}").andExpect(status().isConflict());
        }
        assertNotEquals("moi", clip(0).getPrompt());
        assertNotNull(clip(1).getTaskId());
        gate.open();
        send(post(base + "/redo"), "{\"codes\":\"001\",\"payAgain\":true}").andExpect(status().isOk());
        waitFor(() -> clip(0).getStatus() == ScriptClip.Status.SUCCEEDED, 30);
        assertEquals(1, ark.submits());
    }

    /** "Chạy tất cả", "Chạy lại clip lỗi", chạy đã chọn, chạy theo cảnh: không đụng clip chưa chắc, clip đã có mã chỉ lấy về. */
    @Test
    void bulkButtonsNeverSendAgain() throws Exception {
        String base = "/api/v1/script-projects/" + p.getId();
        gate.open();
        send(post(base + "/start"), "").andExpect(status().isOk());
        send(post(base + "/retry-failed"), "").andExpect(status().isOk());
        send(post(base + "/run-clips"), "{\"clipIds\":[" + clip(0).getId() + "," + clip(1).getId() + "]}").andExpect(status().isOk());
        waitFor(() -> clips.countByProjectIdAndStatus(p.getId(), ScriptClip.Status.SUCCEEDED) == 2, 30);
        assertEquals(2, clips.countByProjectIdAndStatus(p.getId(), ScriptClip.Status.SUCCEEDED));
        assertTrue(clip(0).maybeSent());
        assertEquals(0, ark.submits());
    }

    @Test
    void sentAndUnsureClipsAreCountedApart() throws Exception {
        String base = "/api/v1/script-projects/" + p.getId();
        mvc.perform(get(base)).andExpect(jsonPath("$.counts.MAYBE").value(1)).andExpect(jsonPath("$.counts.SENT").value(1))
                .andExpect(jsonPath("$.counts.FAILED").value(1));
        mvc.perform(get(base + "/clips").param("status", "READY")).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get(base + "/clips").param("status", "SENT")).andExpect(jsonPath("$.items[0].code").value("003"));
        mvc.perform(get(base + "/clips").param("status", "MAYBE")).andExpect(jsonPath("$.items[0].code").value("001"))
                .andExpect(jsonPath("$.items[0].errorTitle").value("Chưa chắc đã gửi"));
        mvc.perform(get(base + "/clips").param("status", "FAILED")).andExpect(jsonPath("$.items[0].code").value("002"));
    }

    /** Task tìm thấy ở trang Task video gắn được về clip để lấy video, không gửi mới. */
    @Test
    void aFoundTaskCanBeGivenBackToItsClip() throws Exception {
        gate.open();
        mvc.perform(get("/api/v1/video-tasks/unclaimed-clips")).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].code").value("001"));
        send(post("/api/v1/video-tasks/cgt-cu-2/clip"), "{\"clipId\":" + clip(0).getId() + "}").andExpect(status().isBadRequest());
        send(post("/api/v1/video-tasks/cgt-tim-thay/clip"), "{\"clipId\":" + clip(0).getId() + "}").andExpect(status().isOk());
        waitFor(() -> clip(0).getStatus() == ScriptClip.Status.SUCCEEDED, 30);
        assertEquals("cgt-tim-thay", clip(0).getTaskId());
        assertEquals(ScriptClip.Status.SUCCEEDED, clip(0).getStatus());
        assertEquals(0, ark.submits());
    }

    @Test
    void oldClipLeftWaitingInDoubtIsShownAsSuch() {
        ScriptClip c = clip(0);
        c.setStatus(ScriptClip.Status.PENDING);
        clips.save(c);
        runner.recover();
        assertEquals(ScriptClip.Status.FAILED, clip(0).getStatus());
        assertTrue(clip(0).maybeSent());
    }

    @Test
    void imagesInDoubtAreSkippedByBulkAndAskedOneByOne() throws Exception {
        ScriptReference r = references.findByProjectIdOrderByKindAscCodeAsc(p.getId()).get(0);
        r.setFileId(null);
        r.setImageStatus(ScriptReference.ImageStatus.FAILED);
        r.setSendingAt(Instant.now());
        references.save(r);
        String url = "/api/v1/script-projects/" + p.getId() + "/references/generate";
        send(post(url), "{}").andExpect(status().is4xxClientError());
        send(post(url), "{\"codes\":[\"LOC-1\"],\"overwrite\":true}").andExpect(status().isConflict());
        assertEquals(ScriptReference.ImageStatus.FAILED, references.findById(r.getId()).orElseThrow().getImageStatus());
        send(post(url), "{\"codes\":[\"LOC-1\"],\"overwrite\":true,\"payAgain\":true}").andExpect(status().isOk());
        assertNull(references.findById(r.getId()).orElseThrow().getSendingAt());
    }
}
