package ark.service.muse;

import java.util.HashSet;
import java.util.Set;

import ark.integration.likemmo.LikemmoClient;

/** Hộp thư Hotmail / Outlook của tài khoản Muse, đọc mã qua API likemmo (không mở web). */
public final class LikemmoInbox implements OtpMailbox {
    private final LikemmoClient client;
    private final LikemmoClient.MailAccount account;
    private volatile String lastError;

    public LikemmoInbox(LikemmoClient client, LikemmoClient.MailAccount account) {
        this.client = client;
        this.account = account;
    }

    @Override
    public Set<String> snapshot() {
        Set<String> keys = new HashSet<>();
        LikemmoClient.Result r = read();
        if (r != null) for (LikemmoClient.Mail m : r.messages()) keys.add(key(m));
        return keys;
    }

    @Override
    public String newCode(Set<String> before) {
        LikemmoClient.Result r = read();
        if (r == null) return null;
        for (LikemmoClient.Mail m : r.messages()) { // mới nhất trước
            if (m.code() == null || m.code().isBlank() || before.contains(key(m))) continue;
            return m.code().trim();
        }
        return null;
    }

    private LikemmoClient.Result read() {
        try {
            LikemmoClient.Result r = client.read(account);
            lastError = r.failed() ? (r.error() != null ? r.error() : "likemmo không đọc được hộp thư") : null;
            return r.failed() ? null : r;
        } catch (Exception e) {
            lastError = e.getMessage();
            return null;
        }
    }

    /** Thư không có id → nhận diện bằng người gửi + tiêu đề + mã. */
    static String key(LikemmoClient.Mail m) {
        return m.from() + "|" + m.subject() + "|" + m.code();
    }

    @Override
    public String describe() {
        return "hộp thư " + account.email() + " (qua likemmo)";
    }

    @Override
    public String lastError() {
        return lastError;
    }
}
