package ark.service.muse;

import org.springframework.stereotype.Component;

import ark.integration.likemmo.LikemmoClient;
import ark.service.MuseAccounts;
import lombok.RequiredArgsConstructor;

/**
 * Chọn hộp thư nhận mã cho tài khoản Muse: có Hotmail (refresh_token + client_id) → likemmo; có link hộp thư tạm → cách cũ.
 */
@Component
@RequiredArgsConstructor
public class MuseMailboxes {
    private final LikemmoClient likemmo;

    /** Tài khoản đăng nhập được bằng email + mã (có một trong hai loại hộp thư). */
    public static boolean canLogin(MuseAccounts.Account a) {
        if (a == null || a.email == null || a.email.isBlank()) return false;
        return a.hasHotmail() || TempMailPlusInbox.matches(a.otpUrl) || TempMailInbox.inboxApi(a.otpUrl, a.email) != null;
    }

    /** Hộp thư của tài khoản; null nếu không có hộp thư nào dùng được. */
    public OtpMailbox forAccount(MuseAccounts.Account a, TempMailInbox.ChromeReader chrome) {
        if (a == null || a.email == null || a.email.isBlank()) return null;
        if (a.hasHotmail()) {
            return new LikemmoInbox(likemmo, new LikemmoClient.MailAccount(a.email, a.mailPassword, a.mailRefreshToken, a.mailClientId));
        }
        if (TempMailPlusInbox.matches(a.otpUrl)) return new TempMailPlusInbox(a.email, a.mailPassword); // tempmail.plus (API riêng)
        String api = TempMailInbox.inboxApi(a.otpUrl, a.email);
        return api == null ? null : new TempMailInbox(api, chrome);
    }
}
