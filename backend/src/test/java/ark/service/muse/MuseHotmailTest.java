package ark.service.muse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ark.integration.likemmo.LikemmoClient;
import ark.service.MuseAccounts;

/** Tài khoản Muse dùng Hotmail (đọc mã qua likemmo): nhập dòng, lưu lại, chọn hộp thư, bỏ mã cũ. */
class MuseHotmailTest {
    @TempDir
    Path dir;

    private static final String GUID = "9e5f94bc-e8a4-4e73-b8be-63364c29d753";

    @Test
    void parsesHotmailLineInBothOrdersWithProxy() {
        var rows = MuseAccounts.parse("a@hotmail.com|pa55|M.C5_BAY.0.U.-long-token!|" + GUID + "\n"
                + "b@outlook.com | pw | " + GUID + " | M.C5_tok2 | 1.2.3.4:8000:u:p\n");
        assertEquals(2, rows.size());
        assertEquals("a@hotmail.com", rows.get(0).email());
        assertEquals("pa55", rows.get(0).mailPassword());
        assertEquals("M.C5_BAY.0.U.-long-token!", rows.get(0).mailRefreshToken());
        assertEquals(GUID, rows.get(0).mailClientId());
        assertNull(rows.get(0).cookie(), "refresh token dài không được nhầm thành cookie");
        assertEquals("M.C5_tok2", rows.get(1).mailRefreshToken());
        assertEquals(GUID, rows.get(1).mailClientId());
        assertEquals("1.2.3.4:8000:u:p", rows.get(1).proxy());
    }

    @Test
    void hotmailAccountPersistsAndPicksLikemmo() {
        Path f = dir.resolve("muse-accounts.json");
        MuseAccounts a = new MuseAccounts(f);
        a.addParsed(MuseAccounts.parse("c@hotmail.com|pw|M.tok|" + GUID + "|5.6.7.8:9000").get(0));
        MuseAccounts again = new MuseAccounts(f);
        MuseAccounts.Account c = again.all().stream().filter(x -> "c@hotmail.com".equals(x.email)).findFirst().orElseThrow();
        assertTrue(c.hasHotmail());
        assertEquals("M.tok", c.mailRefreshToken);
        assertEquals("5.6.7.8:9000", c.proxy, "proxy riêng phải còn sau khi mở lại app");
        assertTrue(MuseMailboxes.canLogin(c));
        assertTrue(new MuseMailboxes(new LikemmoClient()).forAccount(c, null) instanceof LikemmoInbox);
    }

    @Test
    void tempMailAccountStillUsesOldInbox() {
        MuseAccounts a = new MuseAccounts(dir.resolve("m.json"));
        MuseAccounts.Account t = a.addParsed(MuseAccounts.parse("x@tuan89.site | https://tuan89.site/?email=x%40tuan89.site").get(0));
        assertFalse(t.hasHotmail());
        assertTrue(new MuseMailboxes(new LikemmoClient()).forAccount(t, null) instanceof TempMailInbox);
    }

    @Test
    void likemmoInboxIgnoresMailsSeenBeforeLogin() {
        LikemmoClient.Mail old = new LikemmoClient.Mail("Meta", "Your code", "111111");
        LikemmoClient.Mail fresh = new LikemmoClient.Mail("Meta", "Your code", "222222");
        Set<String> before = Set.of(LikemmoInbox.key(old));
        assertTrue(before.contains(LikemmoInbox.key(old)));
        assertFalse(before.contains(LikemmoInbox.key(fresh)));
    }

    @Test
    void likemmoResponseParsedInOrder() throws Exception {
        String json = "{\"success\":true,\"results\":[{\"email\":\"a@outlook.com\",\"status\":\"ok\",\"code\":\"847291\","
                + "\"messages\":[{\"from\":\"x\",\"subject\":\"s\",\"extractedCode\":{\"code\":\"847291\"}}]},"
                + "{\"email\":\"b@hotmail.com\",\"status\":\"empty\",\"messages\":[]}]}";
        var asked = List.of(new LikemmoClient.MailAccount("a@outlook.com", "p", "r", "c"),
                new LikemmoClient.MailAccount("b@hotmail.com", "p", "r", "c"),
                new LikemmoClient.MailAccount("c@hotmail.com", "p", "r", "c"));
        var r = LikemmoClient.parse(json, asked);
        assertEquals("847291", r.get(0).messages().get(0).code());
        assertEquals("empty", r.get(1).status());
        assertTrue(r.get(2).failed(), "thiếu phần tử thì coi như lỗi");
    }
}
