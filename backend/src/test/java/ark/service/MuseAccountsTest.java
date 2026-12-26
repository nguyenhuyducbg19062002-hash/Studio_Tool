package ark.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MuseAccountsTest {
    @TempDir
    Path dir;
    private String oldHome;

    /** Không đọc hồ sơ Chrome thật trong thư mục người dùng (số id mới bỏ qua hồ sơ còn trên đĩa). */
    @org.junit.jupiter.api.BeforeEach
    void fakeHome() {
        oldHome = System.getProperty("user.home");
        System.setProperty("user.home", dir.resolve("home").toString());
    }

    @org.junit.jupiter.api.AfterEach
    void restoreHome() {
        System.setProperty("user.home", oldHome);
    }

    @Test
    void firstRunHasAccountOneOnOldProfile() {
        MuseAccounts a = new MuseAccounts(dir.resolve("muse-accounts.json"));
        assertEquals(1, a.all().size());
        assertEquals("1", a.all().get(0).id);
        assertTrue(MuseAccounts.profileDir("1").endsWith("muse-chrome"));
        assertTrue(MuseAccounts.profileDir("2").endsWith("muse-chrome-2"));
    }

    @Test
    void countsVideosLocksAtLimitAndResets() {
        Path f = dir.resolve("muse-accounts.json");
        MuseAccounts a = new MuseAccounts(f);
        MuseAccounts.Account b = a.add("Phụ");
        assertEquals("2", b.id);
        for (int i = 0; i < 9; i++) a.countVideo("2", 10, 3_600_000L);
        assertFalse(MuseAccounts.exhausted(a.get("2")));
        a.countVideo("2", 10, 3_600_000L);
        assertTrue(MuseAccounts.exhausted(a.get("2")));
        assertEquals(10, a.get("2").used);
        // lưu xuống file, đọc lại vẫn đúng
        MuseAccounts again = new MuseAccounts(f);
        assertEquals(2, again.all().size());
        assertTrue(MuseAccounts.exhausted(again.get("2")));
        again.reset("2");
        assertEquals(0, again.get("2").used);
        assertFalse(MuseAccounts.exhausted(again.get("2")));
    }

    @Test
    void markExhaustedAndDisable() {
        MuseAccounts a = new MuseAccounts(dir.resolve("muse-accounts.json"));
        a.markExhausted("1", 60_000L, "Muse báo hết lượt");
        assertTrue(MuseAccounts.exhausted(a.get("1")));
        a.update("1", "Chính", false);
        assertEquals("Chính", a.get("1").name);
        assertFalse(a.get("1").enabled);
    }

    @Test
    void parsesPastedAccountLines() {
        String text = "alice@mail.test | https://otp.example/read?email=alice | hatch_sess=TOKEN_A\n"
                + "  \n"
                + "bob@mail.test|hatch_sess=TOKEN_B\n"
                + "carol@mail.test | https://otp.example/read?email=carol\n" // email+OTP, không cookie → tài khoản OTP
                + "https://otp.example/read?email=nobody\n"; // chỉ link, không email/cookie → bỏ
        var rows = MuseAccounts.parse(text);
        assertEquals(3, rows.size());
        assertEquals("alice@mail.test", rows.get(0).email());
        assertEquals("https://otp.example/read?email=alice", rows.get(0).otpUrl());
        assertEquals("hatch_sess=TOKEN_A", rows.get(0).cookie());
        assertEquals("bob@mail.test", rows.get(1).email());
        assertEquals("hatch_sess=TOKEN_B", rows.get(1).cookie());
        assertEquals("carol@mail.test", rows.get(2).email());
        assertEquals(null, rows.get(2).cookie());
    }

    @Test
    void parsesEmailOtpLineWithoutCookie() {
        var rows = MuseAccounts.parse("herop17094d7@tuan89.site | https://tuan89.site/?email=herop17094d7%40tuan89.site\n");
        assertEquals(1, rows.size());
        assertEquals("herop17094d7@tuan89.site", rows.get(0).email());
        assertEquals("https://tuan89.site/?email=herop17094d7%40tuan89.site", rows.get(0).otpUrl());
        assertEquals(null, rows.get(0).cookie());
        // dòng chỉ có link, không email, không cookie → bỏ
        assertTrue(MuseAccounts.parse("https://tuan89.site/?email=x").isEmpty());
    }

    @Test
    void inboxApiDerivedFromOtpLink() {
        assertEquals("https://tuan89.site/api/temp-mail/inbox?email=a%40b.site",
                ark.service.muse.TempMailInbox.inboxApi("https://tuan89.site/?email=a%40b.site", "a@b.site"));
        assertEquals(null, ark.service.muse.TempMailInbox.inboxApi(null, "a@b.site"));
    }

    @Test
    void parseCookiesBuildsMuseCookies() {
        var cks = MuseLoginSteps.parseCookies("hatch_sess=abc%3Adef; other=xyz");
        assertEquals(2, cks.size());
        assertEquals("hatch_sess", cks.get(0).get("name"));
        assertEquals("abc%3Adef", cks.get(0).get("value")); // giữ nguyên URL-encode
        assertEquals(".muse.ai", cks.get(0).get("domain"));
        assertEquals(Boolean.TRUE, cks.get(0).get("secure"));
        assertTrue(MuseLoginSteps.parseCookies("  ").isEmpty());
    }

    @Test
    void addWithCookieDedupesByEmail() {
        MuseAccounts a = new MuseAccounts(dir.resolve("muse-accounts.json"));
        MuseAccounts.Account x = a.addWithCookie("z@mail.test", null, "hatch_sess=OLD");
        MuseAccounts.Account y = a.addWithCookie("z@mail.test", null, "hatch_sess=NEW");
        assertEquals(x.id, y.id); // cùng email → cùng tài khoản
        assertEquals("hatch_sess=NEW", a.get(x.id).cookie);
    }

    @Test
    void quotaMessageIsRecognised() {
        String re = MuseService.QUOTA_RE;
        Pattern p = Pattern.compile(re.substring(1, re.lastIndexOf('/')), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        assertTrue(p.matcher("You’ve reached your weekly video generation limit. Upgrade now to create more videos.").find());
        assertTrue(p.matcher("You've reached your video generation limit for today.").find());
        assertTrue(p.matcher("Bạn đã hết lượt tạo video hôm nay.").find());
        assertTrue(p.matcher("Tài khoản đã đạt giới hạn tạo video").find());
        assertTrue(p.matcher("Daily limit reached").find());
        assertFalse(p.matcher("Making it now — exactly one 26-second, 16:9 video from your brief, using all 15 reference images").find());
        assertFalse(p.matcher("Helen keeps trimming as she answers, eyes on the stems.").find());
    }

    /** Hàng chờ: tài khoản cookie chờ → đăng nhập được thì "đang dùng"; hết lượt / lỗi 2 lần thì ra khỏi hàng chờ. */
    @Test
    void rotationStates() {
        MuseAccounts a = new MuseAccounts(dir.resolve("muse-accounts.json"));
        MuseAccounts.Account x = a.addWithCookie("x@mail.com", null, "hatch_sess=abc");
        assertTrue(MuseAccounts.canRotate(x));
        assertTrue(MuseAccounts.waiting(a.get(x.id)));
        a.setCookieApplied(x.id, true, null);
        assertTrue(MuseAccounts.active(a.get(x.id)));
        assertFalse(MuseAccounts.waiting(a.get(x.id)));
        for (int i = 0; i < 5; i++) a.countVideo(x.id, 5, 3_600_000L);
        assertFalse(MuseAccounts.active(a.get(x.id)));
        assertFalse(MuseAccounts.waiting(a.get(x.id)));
        a.retired(x.id, null);
        assertFalse(a.get(x.id).cookieApplied);
        a.reset(x.id);
        assertTrue(MuseAccounts.waiting(a.get(x.id)));
        a.markFailed(x.id, "lỗi 1");
        assertTrue(MuseAccounts.waiting(a.get(x.id)), "lỗi 1 lần: còn thử lại");
        a.markFailed(x.id, "lỗi 2");
        assertTrue(a.get(x.id).failed);
        assertFalse(MuseAccounts.waiting(a.get(x.id)));
        a.setCookieApplied(x.id, true, null);
        assertFalse(a.get(x.id).failed);
        // tài khoản đăng nhập tay (không cookie / hộp thư) không vào hàng chờ
        assertFalse(MuseAccounts.canRotate(a.get("1")));
        // file lưu giữ trạng thái lỗi
        a.markFailed(x.id, "a");
        a.markFailed(x.id, "b");
        assertTrue(new MuseAccounts(dir.resolve("muse-accounts.json")).get(x.id).failed);
    }
}
