package ark.service.muse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ark.integration.likemmo.LikemmoClient;
import ark.service.MuseAccounts;

/** 23/12/2026: dòng tài khoản ngăn bằng Tab + link tempmail.plus; tài khoản mới không dùng lại hồ sơ Chrome cũ còn trên đĩa. */
class MuseTempMailPlusTest {
    @TempDir
    Path home;
    private String oldHome;

    @BeforeEach
    void fakeHome() {
        oldHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
    }

    @AfterEach
    void restore() {
        System.setProperty("user.home", oldHome);
    }

    @Test
    void tabSeparatedTempMailPlusLine() {
        var rows = MuseAccounts.parse("demo123@example.test\thttps://tempmail.plus/en/?demo123@example.test\tFakePin#1\n");
        assertEquals(1, rows.size());
        assertEquals("demo123@example.test", rows.get(0).email());
        assertEquals("https://tempmail.plus/en/?demo123@example.test", rows.get(0).otpUrl());
        assertEquals("FakePin#1", rows.get(0).mailPassword());
        assertNull(rows.get(0).cookie());
        MuseAccounts a = new MuseAccounts(home.resolve("m.json"));
        MuseAccounts.Account x = a.addParsed(rows.get(0));
        assertTrue(MuseMailboxes.canLogin(x));
        assertTrue(new MuseMailboxes(new LikemmoClient()).forAccount(x, null) instanceof TempMailPlusInbox);
    }

    @Test
    void sixDigitCodeFromSubjectOrBody() {
        assertEquals("482913", TempMailPlusInbox.code("482913 is your Meta code"));
        assertNull(TempMailPlusInbox.code("Action needed on your Meta Account"));
        assertNull(TempMailPlusInbox.code("order 1234567"));
    }

    @Test
    void newAccountSkipsLeftoverProfileAndDefaultNotRecreated() throws Exception {
        Path f = home.resolve("m.json");
        MuseAccounts a = new MuseAccounts(f); // lần đầu: có tài khoản 1
        a.remove("1");
        assertTrue(new MuseAccounts(f).all().isEmpty(), "xoá hết rồi mở lại: không tự tạo lại Tài khoản 1");
        Files.createDirectories(MuseAccounts.profileDir("1"));
        Files.createDirectories(MuseAccounts.profileDir("2")); // hồ sơ cũ còn sót
        MuseAccounts b = new MuseAccounts(f);
        assertEquals("3", b.add("mới").id, "bỏ qua số có hồ sơ cũ");
        assertFalse(MuseProfiles.orphans(b.all()).isEmpty());
        assertEquals(2, MuseProfiles.orphans(b.all()).size());
    }

    @Test
    void brokenTabAccountRepairedOnLoad() throws Exception {
        Path f = home.resolve("m.json");
        String raw = "demo@example.test\\thttps://tempmail.plus/en/?demo@example.test\\tpw";
        Files.writeString(f, "[{\"id\":\"2\",\"name\":\"" + raw + "\",\"email\":\"" + raw + "\"}]");
        MuseAccounts.Account x = new MuseAccounts(f).get("2");
        assertEquals("demo@example.test", x.email);
        assertEquals("demo@example.test", x.name);
        assertEquals("https://tempmail.plus/en/?demo@example.test", x.otpUrl);
    }
}
