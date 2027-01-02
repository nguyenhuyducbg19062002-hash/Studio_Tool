package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 02/01/2027: chỉ câu trả lời rõ ràng của máy chủ quản lý mới được đổi quyền dùng app. */
class LicenseClientTest {
    @TempDir Path dir;
    FakeLicenseServer server;
    LicenseClient client;
    Path store;

    @BeforeEach
    void login() throws Exception {
        server = new FakeLicenseServer(0);
        store = dir.resolve("studio.json");
        client = new LicenseClient("studio", server.url(), server.publicKey(), "test", store);
        assertEquals(LicenseClient.State.OK, client.login("a", "b").state());
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void brokenOrForeignAnswersKeepTheOfflineLease() {
        String html = "<html><body>Đăng nhập Wi-Fi</body></html>";
        for (FakeLicenseServer.Answer a : new FakeLicenseServer.Answer[] {
                new FakeLicenseServer.Answer(200, html), new FakeLicenseServer.Answer(200, "{\"ok\":true}"),
                new FakeLicenseServer.Answer(401, html), new FakeLicenseServer.Answer(403, html), new FakeLicenseServer.Answer(403, "{}"),
                new FakeLicenseServer.Answer(403, "{\"code\":\"RATE_LIMITED\",\"error\":\"x\"}"), new FakeLicenseServer.Answer(200, "[1]"),
                new FakeLicenseServer.Answer(500, html), new FakeLicenseServer.Answer(503, "")}) {
            server.answer = a;
            assertEquals(LicenseClient.State.OFFLINE_OK, client.check().state(), a.toString());
        }
        server.allow();
        server.badSignature = true;
        assertEquals(LicenseClient.State.OFFLINE_OK, client.check().state(), "giấy phép sai chữ ký");
        server.badSignature = false;
        server.leaseMs = -1000;
        assertEquals(LicenseClient.State.OFFLINE_OK, client.check().state(), "giấy phép đã hết hạn");
        assertThrows(IllegalStateException.class, () -> client.login("a", "b"));
        server.leaseMs = FakeLicenseServer.DAY;
        assertEquals(LicenseClient.State.OK, client.check().state(), "phiên vẫn còn sau mọi câu trả lời hỏng");
    }

    @Test
    void clearRefusalEndsTheSessionWithItsReason() {
        server.deny(403, "DISABLED", "Tài khoản đã bị khóa. Liên hệ admin.");
        LicenseClient.Status s = client.check();
        assertEquals(LicenseClient.State.NEED_LOGIN, s.state());
        assertEquals("Tài khoản đã bị khóa. Liên hệ admin.", s.message());
        assertFalse(Files.exists(store));
    }

    /** Đồng hồ máy chạy sai không làm giấy phép vừa nhận bị coi là hết hạn: so theo giờ máy chủ. */
    @Test
    void leaseExpiryFollowsTheServerClock() {
        long exp = java.time.Instant.parse("2027-01-05T00:00:00Z").toEpochMilli(), wrong = exp + FakeLicenseServer.DAY;
        assertFalse(LicenseClient.expired(exp, "Sat, 2 Jan 2027 00:00:00 GMT", wrong));
        assertTrue(LicenseClient.expired(exp, "Wed, 6 Jan 2027 00:00:00 GMT", 0));
        assertTrue(LicenseClient.expired(exp, null, wrong));
    }

    /** Máy chủ treo lúc đăng xuất thì phiên trên máy cũng phải hết rồi. */
    @Test
    void loggingOutClearsThisMachineFirst() {
        boolean[] there = {true};
        server.onLogout = () -> there[0] = Files.exists(store);
        client.logout();
        assertFalse(there[0]);
    }

    @Test
    void serverDownUsesTheLeaseUntilItExpires() throws Exception {
        server.leaseMs = 1500;
        assertEquals(LicenseClient.State.OK, client.check().state());
        server.close();
        assertEquals(LicenseClient.State.OFFLINE_OK, client.check().state());
        Thread.sleep(1600);
        assertEquals(LicenseClient.State.NEED_LOGIN, client.check().state());
        assertTrue(Files.exists(store), "hết hạn offline không xóa phiên: có mạng lại là dùng tiếp");
    }

    @Test
    void loginWithAnInvalidLeaseDoesNotReplaceTheSavedSession() throws Exception {
        String before = Files.readString(store);
        server.badSignature = true;
        assertThrows(IllegalStateException.class, () -> client.login("a", "b"));
        assertEquals(before, Files.readString(store));
    }

    /** Lỗi đăng nhập không in địa chỉ máy chủ hay mã HTTP. */
    @Test
    void loginErrorsAreInPlainWords() {
        server.answer = new FakeLicenseServer.Answer(500, "<html>");
        for (boolean down : new boolean[] {false, true}) {
            if (down) server.close();
            for (org.junit.jupiter.api.function.Executable call : new org.junit.jupiter.api.function.Executable[] {
                    () -> client.login("a", "b"), () -> client.changePassword("a", "b", "cdefghij")}) {
                String m = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, call).getMessage();
                assertFalse(m.contains("http") || m.contains("HTTP") || m.contains("127.0.0.1") || m.contains("500"), m);
            }
        }
    }
}
