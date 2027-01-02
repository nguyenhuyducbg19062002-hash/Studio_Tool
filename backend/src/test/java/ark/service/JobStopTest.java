package ark.service;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import ark.entity.JobRecord;
import ark.repository.JobRecordRepository;
import ark.service.access.WorkGate;

/** Trang Tạo video: việc đã gửi không bị coi là đã hủy / hỏng chỉ vì app dừng hay mất mạng, và không bị chạy lại khi đã xong. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:job-stop;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
class JobStopTest {
    @MockBean JobResumer resumer;
    @Autowired JobService jobs;
    @Autowired JobRecordRepository records;
    @Autowired WorkGate gate;

    private JobRecord waitDone(String id) throws Exception {
        for (int i = 0; i < 100 && jobs.runningCount() > 0; i++) Thread.sleep(50);
        return records.findById(id).orElseThrow();
    }

    /** Cổng đóng rồi mở lại ngay (người dùng đăng nhập lại kịp) trước khi job thoát xong. */
    @Test
    void reopeningTheGateDoesNotTurnAStoppedJobIntoACancelledOne() throws Exception {
        gate.open();
        String id = jobs.start(JobRecord.VIDEO, "v", ctx -> {
            ctx.send(() -> "cgt-1");
            gate.close();
            assertTrue(ctx.isCancelled());
            gate.open();
            throw new InterruptedException();
        }).id();
        JobRecord r = waitDone(id);
        assertEquals(JobRecord.Status.RUNNING, r.getStatus(), r.getError());
        assertEquals("cgt-1", r.getTaskId());
        r.setStatus(JobRecord.Status.CANCELLED);
        records.save(r);
    }

    @Test
    void sentJobSurvivesALostConnection() throws Exception {
        gate.open();
        String id = jobs.start(JobRecord.VIDEO, "v", ctx -> {
            ctx.send(() -> "cgt-2");
            throw new IOException("HTTP/1.1 header parser received no bytes");
        }).id();
        JobRecord r = waitDone(id);
        assertEquals(JobRecord.Status.RUNNING, r.getStatus());
        assertEquals("cgt-2", r.getTaskId());
        r.setStatus(JobRecord.Status.CANCELLED);
        records.save(r);
    }

    /** Danh sách job dở đọc ra trước khi job kết thúc: không chạy lại job đã xong. */
    @Test
    void finishedJobIsNotResumedFromAStaleList() throws Exception {
        gate.open();
        JobRecord r = new JobRecord();
        r.setId("cu-1");
        r.setType(JobRecord.VIDEO);
        r.setTitle("v");
        r.setTaskId("cgt-3");
        r.setCreatedAt(Instant.now());
        r.setStatus(JobRecord.Status.RUNNING);
        records.save(r);
        List<JobRecord> stale = jobs.interruptedVideos();
        assertEquals(1, stale.size());
        r.setStatus(JobRecord.Status.SUCCEEDED);
        records.save(r);
        AtomicInteger runs = new AtomicInteger();
        jobs.resume(stale.get(0), ctx -> runs.incrementAndGet());
        assertEquals(JobRecord.Status.SUCCEEDED, waitDone("cu-1").getStatus());
        assertEquals(0, runs.get());
    }
}
