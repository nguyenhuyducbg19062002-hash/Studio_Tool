package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 02/01/2027: quyền nhớ trong bộ nhớ phải hết theo hạn giấy phép và theo câu trả lời mới nhất của máy chủ. */
class LicenseServiceTest {
    @TempDir Path dir;
    FakeLicenseServer server;
    LicenseService license;

    @BeforeEach
    void start() throws Exception {
        server = new FakeLicenseServer(0);
        license = new LicenseService(new LicenseClient("studio", server.url(), server.publicKey(), "test", dir.resolve("s.json")));
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void offlineLeaseStopsWorkingWhenItExpiresEvenIfNobodyAsksAgain() throws Exception {
        server.leaseMs = 1500;
        license.login("a", "b");
        server.close();
        license.recheck();
        assertTrue(license.allowedCached(), "giấy phép offline còn hạn");
        Thread.sleep(1700);
        assertFalse(license.allowedCached());
        assertEquals(false, license.status(false).get("allowed"));
    }

    @Test
    void confirmedOnlineAccessSurvivesAWrongClock() throws Exception {
        LicenseClient fast = org.mockito.Mockito.mock(LicenseClient.class); // máy chạy nhanh giờ: giấy phép vừa cấp đã trông như hết hạn
        org.mockito.Mockito.when(fast.login("a", "b")).thenReturn(new LicenseClient.Status(LicenseClient.State.OK, "", "a", "a", "user",
                java.util.List.of(), System.currentTimeMillis() - 60_000));
        license = new LicenseService(fast);
        license.login("a", "b");
        assertTrue(license.allowedCached());
    }

    @Test
    void recheckRevokesAndKeepsTheReason() {
        license.login("a", "b");
        server.deny(403, "DISABLED", "Tài khoản đã bị khóa.");
        license.recheck();
        assertFalse(license.allowedCached());
        assertFalse(license.loggedOut());
        server.allow();
        license.recheck(); // phiên đã bị xóa: không tự vào lại, không mất lý do
        assertEquals("Tài khoản đã bị khóa.", license.status(true).get("message"));
        license.login("a", "b");
        assertTrue(license.allowedCached());
    }

    @Test
    void logoutIsToldApartFromRevocation() {
        license.login("a", "b");
        license.logout();
        assertFalse(license.allowedCached());
        assertTrue(license.loggedOut());
        license.login("a", "b");
        assertFalse(license.loggedOut());
    }
}
