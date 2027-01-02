package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import ark.config.Config;
import ark.entity.JobRecord;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.integration.byteplus.Models;
import ark.repository.JobRecordRepository;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.service.access.NetworkProbe;

/** Việc đã trả tiền: bấm Dừng, xóa dự án, đổi nền tảng, link tải hỏng, tạo lại… đều không được mất hay trả tiền lần hai. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:paid-work;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureMockMvc(addFilters = false)
class PaidWorkTest {
    @Autowired org.springframework.context.ApplicationContext ctx;
    @Autowired MockMvc mvc;
    @Autowired ark.service.access.WorkGate gate;
    @Autowired Config config;
    @Autowired ScriptProjectRepository projects;
    @Autowired ScriptClipRepository clips;
    @Autowired JobRecordRepository jobs;
    @Autowired JobService jobService;
    @Autowired ScriptService scripts;
    @MockBean NetworkProbe probe;
    FakeArkServer ark;

    @BeforeEach
    void setUp() throws Exception {
        ark = new FakeArkServer(0);
        org.mockito.Mockito.when(probe.online()).thenReturn(true);
        config.setBaseUrl(ark.url());
        config.setApiKey("khoa-gia");
        config.setOutputDir(java.nio.file.Path.of("target", "test-data", "output").toAbsolutePath().toString());
        config.setString("upscale_enabled", "false");
        gate.close();
    }

    @AfterEach
    void stop() throws Exception {
        gate.close();
        waitFor(() -> jobService.runningCount() == 0, 10);
        projects.deleteAll();
        clips.deleteAll();
        jobs.deleteAll();
        ark.close();
    }

    private static void waitFor(BooleanSupplier ok, int seconds) throws InterruptedException {
        for (int i = 0; i < seconds * 5 && !ok.getAsBoolean(); i++) Thread.sleep(200);
    }

    private ScriptClip clip(ScriptProject p, int i) {
        return clips.findByProjectIdOrderBySeq(p.getId()).get(i);
    }

    private ScriptProject paused(int n) throws Exception {
        ScriptProject p = ScriptFixtures.runningProject(ctx, n);
        p.setStatus(ScriptProject.Status.PAUSED);
        return projects.save(p);
    }

    private void sent(ScriptClip c, String task, ScriptClip.Status status) {
        c.setTaskId(task);
        c.setStatus(status);
        clips.save(c);
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // ---------- link tải hỏng ----------

    /** Một clip có link tải không tới được, máy vẫn có mạng: chỉ clip đó hết lần thử, hàng chạy tiếp. */
    @ParameterizedTest
    @ValueSource(ints = {1, 3})
    void oneDeadLinkDoesNotHoldTheQueue(int parallel) throws Exception {
        ark.done = true;
        ark.videoUrls.put("cgt-gia-1", "http://khong-co-may-nay.invalid/v.mp4");
        ScriptProject p = ScriptFixtures.runningProject(ctx, 4);
        p.setMaxParallel(parallel);
        projects.save(p);
        gate.open();
        waitFor(() -> clips.countByProjectIdAndStatus(p.getId(), ScriptClip.Status.SUCCEEDED) == 3
                && clips.countByProjectIdAndStatus(p.getId(), ScriptClip.Status.FAILED) == 1, 60);
        assertEquals(3, clips.countByProjectIdAndStatus(p.getId(), ScriptClip.Status.SUCCEEDED));
        ScriptClip dead = clips.findByProjectIdOrderBySeq(p.getId()).stream().filter(c -> "cgt-gia-1".equals(c.getTaskId())).findFirst().orElseThrow();
        assertEquals(ScriptClip.Status.FAILED, dead.getStatus());
        assertEquals(4, ark.submits());
    }

    // ---------- bấm Dừng ----------

    /** Dừng đúng lúc video vừa xong: lấy về, không xóa task. */
    @Test
    void stoppingAFinishedTaskFetchesIt() throws Exception {
        ScriptProject p = ScriptFixtures.runningProject(ctx, 1);
        gate.open();
        waitFor(() -> ark.calls.stream().anyMatch(s -> s.startsWith("GET")), 20);
        Thread.sleep(1500);
        ark.done = true;
        scripts.cancelClip(clip(p, 0).getId());
        waitFor(() -> clip(p, 0).getStatus() != ScriptClip.Status.GENERATING, 20);
        assertEquals(0, ark.deletes());
        assertEquals(ScriptClip.Status.SUCCEEDED, clip(p, 0).getStatus(), clip(p, 0).getError());
    }

    @Test
    void stoppingARunningTaskKeepsItAndAQueuedOneIsCancelled() throws Exception {
        ScriptProject p = ScriptFixtures.runningProject(ctx, 1);
        gate.open();
        waitFor(() -> ark.calls.stream().anyMatch(s -> s.startsWith("GET")), 20);
        scripts.cancelClip(clip(p, 0).getId());
        waitFor(() -> clip(p, 0).getStatus() == ScriptClip.Status.CANCELLED, 20);
        assertEquals(0, ark.deletes());
        assertNotNull(clip(p, 0).getTaskId());

        ark.taskStatus = "queued";
        ScriptProject q = ScriptFixtures.runningProject(ctx, 1);
        waitFor(() -> clip(q, 0).getTaskId() != null, 20);
        scripts.cancelClip(clip(q, 0).getId());
        waitFor(() -> clip(q, 0).getStatus() == ScriptClip.Status.CANCELLED, 20);
        assertEquals(1, ark.deletes());
        assertNull(clip(q, 0).getTaskId());
    }

    /** Trang Task video: bản ghi trên màn hình đã cũ hoặc video chưa lấy về thì không xóa. */
    @Test
    void aTaskWhoseVideoIsNotFetchedIsNotDeleted() throws Exception {
        ark.done = true;
        mvc.perform(delete("/api/v1/video-tasks/cgt-gia-9").param("seen", "queued")).andExpect(status().isBadRequest());
        ScriptProject p = paused(1);
        sent(clip(p, 0), "cgt-cu-1", ScriptClip.Status.FAILED);
        mvc.perform(delete("/api/v1/video-tasks/cgt-cu-1").param("seen", "succeeded")).andExpect(status().isBadRequest());
        assertEquals(0, ark.deletes());
        mvc.perform(delete("/api/v1/video-tasks/cgt-khac").param("seen", "succeeded")).andExpect(status().isNoContent());
        assertEquals(1, ark.deletes());
    }

    // ---------- xóa dự án ----------

    @Test
    void deletingAProjectWithPaidClipsAsks() throws Exception {
        ScriptProject p = paused(3);
        sent(clip(p, 0), "cgt-cu-1", ScriptClip.Status.FAILED);
        ScriptClip b = clip(p, 1);
        b.setStatus(ScriptClip.Status.FAILED);
        b.setSendingAt(Instant.now());
        clips.save(b);
        String url = "/api/v1/script-projects/" + p.getId();
        String said = mvc.perform(delete(url)).andExpect(status().isConflict()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(said.contains("2 clip") && said.contains("001") && said.contains("002"), said);
        assertTrue(projects.existsById(p.getId()));
        mvc.perform(delete(url).param("paidLost", "true")).andExpect(status().isNoContent());
        ScriptProject q = paused(1);
        mvc.perform(delete("/api/v1/script-projects/" + q.getId())).andExpect(status().isNoContent());
    }

    // ---------- đổi nền tảng ----------

    /** Dự án đã đổi sang Veo (chưa có tài khoản Google): clip đã trả tiền ở BytePlus vẫn lấy về được. */
    @ParameterizedTest
    @ValueSource(strings = {"retry-failed", "run-clips"})
    void paidClipsAreFetchedAfterChangingPlatform(String how) throws Exception {
        ark.done = true;
        ScriptProject p = paused(2);
        sent(clip(p, 0), "cgt-cu-1", ScriptClip.Status.FAILED);
        ScriptClip b = clip(p, 1);
        b.setStatus(ScriptClip.Status.FAILED);
        clips.save(b);
        p.setEngine("VEO");
        projects.save(p);
        ScriptClip a = clip(p, 0);
        a.setRefCodes("LOC-1,CHUA-CO"); // ảnh còn thiếu không cản việc lấy video về
        clips.save(a);
        gate.open();
        postJson("/api/v1/script-projects/" + p.getId() + "/" + how, "{\"clipIds\":[" + clip(p, 0).getId() + "]}").andExpect(status().isOk());
        waitFor(() -> clip(p, 0).getStatus() == ScriptClip.Status.SUCCEEDED, 30);
        assertEquals(ScriptClip.Status.SUCCEEDED, clip(p, 0).getStatus(), clip(p, 0).getError());
        assertEquals(0, ark.submits());
    }

    // ---------- trang Tạo ảnh / Tạo video ----------

    private static final String VIDEO = "{\"model\":\"dreamina-seedance-2-0-260128\",\"mode\":\"TEXT\",\"prompt\":\"mèo\",\"resolution\":\"720p\",\"ratio\":\"9:16\",\"duration\":5%s}";

    private JobRecord onlyJob() throws Exception {
        waitFor(() -> jobService.runningCount() == 0, 20);
        List<JobRecord> all = jobs.findAll();
        return all.get(all.size() - 1);
    }

    @Test
    void creatingAgainAfterAnUnclearAnswerAsks() throws Exception {
        gate.open();
        ark.submitStatus = 500;
        String url = "/api/v1/videos/generations";
        postJson(url, VIDEO.formatted("")).andExpect(status().isAccepted());
        assertEquals(JobRecord.Status.FAILED, onlyJob().getStatus());
        ark.submitStatus = 200;
        postJson(url, VIDEO.formatted("")).andExpect(status().isConflict());
        assertEquals(1, ark.submits());
        ark.done = true;
        postJson(url, VIDEO.formatted(",\"paidSeen\":[\"" + onlyJob().getId() + "\"]")).andExpect(status().isAccepted());
        onlyJob();
        postJson(url, VIDEO.formatted("")).andExpect(status().isAccepted()); // đã đồng ý một lần thì thôi hỏi
        onlyJob();
        assertEquals(3, ark.submits());
    }

    /** Lượt BytePlus chưa chắc; đồng ý gửi ở boyesir không được xóa cảnh báo của BytePlus. */
    @Test
    void agreeingAtOneProviderKeepsTheWarningOfAnother() throws Exception {
        gate.open();
        config.setBoyesirKey("khoa-gia");
        config.setString("boyesir_base_url", ark.url());
        ark.submitStatus = 500;
        String bytePlus = "/api/v1/videos/generations", boyesir = "/api/v1/boyesir/videos";
        postJson(bytePlus, VIDEO.formatted("")).andExpect(status().isAccepted());
        onlyJob();
        String body = "{\"model\":\"nd-seedance-2.0-720p\",\"prompt\":\"chó\",\"duration\":5}";
        postJson(boyesir, body).andExpect(status().isAccepted()); // máy chủ giả trả câu không đọc được → chưa chắc
        onlyJob();
        assertEquals(2, jobs.findAll().stream().filter(j -> Boolean.TRUE.equals(j.getMaybePaid())).count());
        postJson(bytePlus, VIDEO.formatted("")).andExpect(status().isConflict());
        assertEquals(1, ark.submits());
    }

    private static final String IMAGE = "{\"model\":\"" + Models.IMAGE.get(0).id() + "\",\"prompt\":\"mèo\",\"size\":\"2K\"}";

    /** Ảnh đã tạo (đã tính tiền) mà tải về lỗi: nói đúng là đã tính tiền, bấm lại thì hỏi. */
    @ParameterizedTest
    @ValueSource(strings = {"500", "http://khong-co-may-nay.invalid/i.jpeg"})
    void anImageMadeButNotDownloadedIsStillPaid(String why) throws Exception {
        gate.open();
        if (why.equals("500")) ark.downloadStatus = 500;
        else ark.submitBody = "{\"data\":[{\"url\":\"" + why + "\"}]}";
        postJson("/api/v1/images/generations", IMAGE).andExpect(status().isAccepted());
        JobRecord j = onlyJob();
        assertEquals(JobRecord.Status.FAILED, j.getStatus());
        assertTrue(j.getError().contains("đã tính tiền"), j.getError());
        ark.downloadStatus = 200;
        postJson("/api/v1/images/generations", IMAGE).andExpect(status().isConflict());
        if (why.equals("500")) {
            mvc.perform(post("/api/v1/jobs/" + j.getId() + "/fetch-images")).andExpect(status().isOk());
            JobRecord again = onlyJob();
            assertEquals(JobRecord.Status.SUCCEEDED, again.getStatus());
            assertTrue(!again.hasLinks() && !Boolean.TRUE.equals(again.getMaybePaid()));
        }
        assertEquals(1, ark.images());
    }

    /** Đường tải chập chờn: tự tải lại, không gửi lần hai. */
    @Test
    void aShakyDownloadIsTriedAgain() throws Exception {
        gate.open();
        ark.downloadStatus = 503;
        postJson("/api/v1/images/generations", IMAGE).andExpect(status().isAccepted());
        waitFor(() -> ark.images() == 1, 20);
        Thread.sleep(800);
        ark.downloadStatus = 200;
        assertEquals(JobRecord.Status.SUCCEEDED, onlyJob().getStatus());
        assertEquals(1, ark.images());
    }

    /** Trả lời 200 không đọc được: câu lỗi phải nói có thể đã tính tiền. */
    @Test
    void anEmptyAnswerSaysItMayHaveCost() throws Exception {
        gate.open();
        ark.submitBody = "{}";
        postJson("/api/v1/videos/generations", VIDEO.formatted("")).andExpect(status().isAccepted());
        assertTrue(onlyJob().getError().contains("có thể đã tính tiền"), onlyJob().getError());
        ark.submitBody = "<html>";
        jobs.deleteAll();
        postJson("/api/v1/images/generations", IMAGE).andExpect(status().isAccepted());
        assertTrue(onlyJob().getError().contains("có thể đã tính tiền"), onlyJob().getError());
    }

    /** boyesir nhiều video: app tắt ngang lúc gửi video 2 thì bản ghi không còn trỏ về video 1, chỉ còn dấu chưa chắc. */
    @Test
    void sendingTheNextVideoForgetsTheFirstTask() throws Exception {
        gate.open();
        JobRecord[] during = new JobRecord[1];
        jobService.start("video", "t", c -> {
            c.send(() -> "boyesir:1");
            c.send(() -> {
                during[0] = jobs.findAll().get(0);
                return "boyesir:2";
            });
        });
        onlyJob();
        assertNull(during[0].getTaskId());
        assertTrue(during[0].getMaybePaid());
    }

    /** Google báo video hỏng hẳn (lỗi được bọc lại): không còn gì để trả tiền lần hai. */
    @Test
    void aWrappedFlowFailureIsFinal() throws Exception {
        gate.open();
        jobService.start("video", "t", c -> {
            c.send(() -> "veo:1:x");
            throw new IllegalStateException("Google Flow: hỏng", new ark.integration.flow.FlowException("PUBLIC_ERROR_AUDIO_FILTERED", 0, "hỏng"));
        });
        assertTrue(!Boolean.TRUE.equals(onlyJob().getMaybePaid()));
    }

    /** Task báo hỏng thật thì báo lỗi ngay, không theo dõi lại mãi, và tạo lại không phải hỏi. */
    @Test
    void aFailedVideoIsReportedAndFree() throws Exception {
        gate.open();
        ark.taskStatus = "failed";
        postJson("/api/v1/videos/generations", VIDEO.formatted("")).andExpect(status().isAccepted());
        assertEquals(JobRecord.Status.FAILED, onlyJob().getStatus());
        postJson("/api/v1/videos/generations", VIDEO.formatted("")).andExpect(status().isAccepted());
        onlyJob();
    }

    /** Bấm Dừng khi video đã gửi: bên kia vẫn làm và tính tiền. */
    @Test
    void creatingAgainAfterStoppingASentVideoAsks() throws Exception {
        gate.open();
        postJson("/api/v1/videos/generations", VIDEO.formatted("")).andExpect(status().isAccepted());
        waitFor(() -> ark.calls.stream().anyMatch(s -> s.startsWith("GET")), 20);
        jobService.cancel(jobs.findAll().get(0).getId());
        onlyJob();
        postJson("/api/v1/videos/generations", VIDEO.formatted("")).andExpect(status().isConflict());
        assertEquals(1, ark.submits());
    }

    // ---------- gắn / gỡ task ----------

    private ScriptClip unsure(ScriptProject p, int i) {
        ScriptClip c = clip(p, i);
        c.setStatus(ScriptClip.Status.FAILED);
        c.setSendingAt(Instant.now());
        c.setSentVia("BytePlus · gia");
        return clips.save(c);
    }

    private ResultActions attach(String task, ScriptClip c) throws Exception {
        return postJson("/api/v1/video-tasks/" + task + "/clip", "{\"clipId\":" + c.getId() + "}");
    }

    /** Gắn nhầm → gỡ → gắn lại clip đúng; không gửi, không xóa task. */
    @Test
    void aWrongAttachmentCanBeUndone() throws Exception {
        ark.done = true;
        gate.open();
        ScriptProject p = paused(2);
        ScriptClip a = unsure(p, 0), b = unsure(p, 1);
        Instant was = clip(p, 0).getSendingAt();
        attach("cgt-tim-thay", a).andExpect(status().isOk());
        waitFor(() -> clip(p, 0).getStatus() == ScriptClip.Status.SUCCEEDED, 20);
        attach("cgt-tim-thay", b).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/video-tasks/cgt-tim-thay/clip")).andExpect(status().isNoContent());
        assertTrue(clip(p, 0).maybeSent());
        assertEquals(was, clip(p, 0).getSendingAt());
        assertNull(clip(p, 0).getFileId());
        attach("cgt-tim-thay", b).andExpect(status().isOk());
        waitFor(() -> clip(p, 1).getStatus() == ScriptClip.Status.SUCCEEDED, 20);
        assertEquals("cgt-tim-thay", clip(p, 1).getTaskId());
        assertEquals(0, ark.submits());
        assertEquals(0, ark.deletes());
    }

    @Test
    void aTaskStillRunningCanBeDetached() throws Exception {
        gate.open();
        ark.taskStatus = "queued";
        ScriptProject p = paused(1);
        attach("cgt-dang-cho", unsure(p, 0)).andExpect(status().isOk());
        waitFor(() -> clip(p, 0).getStatus() == ScriptClip.Status.GENERATING, 20);
        mvc.perform(delete("/api/v1/video-tasks/cgt-dang-cho/clip")).andExpect(status().isNoContent());
        assertTrue(clip(p, 0).maybeSent());
        assertEquals(0, ark.deletes());
    }

    @Test
    void onlyAnUnownedTaskCanBeAttached() throws Exception {
        ScriptProject p = paused(2);
        ScriptClip a = unsure(p, 0);
        postJson("/api/v1/video-tasks/cgt-x/clip", "{}").andExpect(status().isBadRequest());
        JobRecord r = new JobRecord();
        r.setId("le-1");
        r.setType(JobRecord.VIDEO);
        r.setTitle("v");
        r.setTaskId("cgt-le");
        r.setCreatedAt(Instant.now());
        r.setStatus(JobRecord.Status.SUCCEEDED);
        jobs.save(r);
        attach("cgt-le", a).andExpect(status().isBadRequest());
        sent(clip(p, 1), "cgt-tu-gui", ScriptClip.Status.FAILED);
        mvc.perform(delete("/api/v1/video-tasks/cgt-tu-gui/clip")).andExpect(status().isBadRequest());
    }

    /** Hai tab gắn cùng một task vào hai clip cùng lúc: chỉ một lần được. */
    @Test
    void attachingAtTheSameTimeGivesTheTaskToOneClip() throws Exception {
        ScriptProject p = paused(2);
        List<ScriptClip> both = List.of(unsure(p, 0), unsure(p, 1));
        List<Integer> codes = both.parallelStream().map(c -> {
            try {
                return attach("cgt-chung", c).andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).sorted().toList();
        assertEquals(List.of(200, 400), codes);
        assertEquals(1, clips.findByTaskIdIn(List.of("cgt-chung")).size());
    }

    // ---------- đang sửa ----------

    /** Lọc "Sẵn sàng", clip đang mở để gõ vừa được gửi: dòng vẫn còn trong kết quả. */
    @Test
    void aClipBeingEditedStaysInAFilteredList() throws Exception {
        ScriptProject p = paused(3);
        sent(clip(p, 1), "cgt-cu-1", ScriptClip.Status.GENERATING);
        var get = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/script-projects/" + p.getId() + "/clips").param("status", "READY");
        mvc.perform(get.param("keep", clip(p, 1).getId() + ",999999"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.items[*].code").value(org.hamcrest.Matchers.contains("001", "002", "003")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.total").value(2));
    }

    // ---------- clip đã xong ----------

    @Test
    void makingAFinishedClipAgainAsks() throws Exception {
        ScriptProject p = paused(1);
        sent(clip(p, 0), "cgt-cu-1", ScriptClip.Status.SUCCEEDED);
        String one = "/api/v1/script-clips/" + clip(p, 0).getId() + "/run";
        mvc.perform(post(one)).andExpect(status().isConflict());
        mvc.perform(post(one).param("payAgain", "true")).andExpect(status().isOk());
    }
}
