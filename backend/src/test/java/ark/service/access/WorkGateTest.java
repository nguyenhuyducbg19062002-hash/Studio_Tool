package ark.service.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class WorkGateTest {
    @Test
    void closedGateSendsNothing() throws Exception {
        WorkGate g = new WorkGate();
        assertThrows(WorkGate.Stopped.class, () -> g.send(() -> "gửi"));
        g.open();
        g.drain();
        assertEquals("gửi", g.send(() -> "gửi"));
        g.close();
        g.drain(); // đã đóng thì không tự mở lại
        assertThrows(WorkGate.Stopped.class, g::check);
    }

    /** Đang gửi dở lúc hết giờ: app chờ có mã việc rồi mới tắt, và phần đã gửi không bị ngắt giữa chừng. */
    @SuppressWarnings("unchecked")
    @Test
    void shutdownWaitsForTheSendInProgress() throws Exception {
        WorkGate g = new WorkGate();
        g.open();
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch sending = new CountDownLatch(1), done = new CountDownLatch(1);
        new Thread(() -> {
            try {
                g.send(() -> {
                    sending.countDown();
                    Thread.sleep(600);
                    g.check();
                    events.add("có mã");
                    return null;
                });
            } catch (Exception e) {
                events.add("lỗi " + e);
            }
        }).start();
        sending.await();
        ObjectProvider<BackgroundWork> works = mock(ObjectProvider.class);
        when(works.orderedStream()).thenReturn(Stream.of(new BackgroundWork() {
            public int activeWork() { return 0; }
            public void parked(String reason) { events.add("dừng: " + reason); }
        }));
        g.close();
        new AppStopper(g, works, () -> {
            events.add("tắt");
            done.countDown();
        }, Duration.ofSeconds(10), Duration.ofSeconds(1)).shutDown("hết giờ");
        done.await();
        assertEquals(List.of("có mã", "dừng: hết giờ", "tắt"), events);
    }

    @Test
    void aHungSendDoesNotBlockForever() throws Exception {
        WorkGate g = new WorkGate();
        g.open();
        Thread t = new Thread(() -> {
            try {
                g.send(() -> {
                    Thread.sleep(60_000);
                    return null;
                });
            } catch (Exception ignored) {
                // dọn sau test
            }
        });
        t.start();
        while (t.getState() != Thread.State.TIMED_WAITING) Thread.sleep(10);
        assertFalse(g.awaitSends(Duration.ofMillis(200)));
        t.interrupt();
        assertTrue(g.awaitSends(Duration.ofSeconds(5)));
    }

    @Test
    void oneReachablePointMeansOnline() throws Exception {
        try (ServerSocket s = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
             ServerSocket dead = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            String up = "127.0.0.1:" + s.getLocalPort(), down = "127.0.0.1:" + dead.getLocalPort();
            dead.close();
            assertTrue(new SocketNetworkProbe(List.of(down, up)).online());
            assertFalse(new SocketNetworkProbe(List.of(down, "khong-ton-tai.invalid:443")).online());
        }
    }
}
