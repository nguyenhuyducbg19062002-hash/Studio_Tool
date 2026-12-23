package ark.service.muse;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ark.integration.byteplus.Json;

/**
 * Hộp thư tempmail.plus (link bên bán dạng https://tempmail.plus/en/?email@fexpost.com): đọc qua API công khai của trang,
 * không mở web. GET /api/mails?email=…&limit=20 → mail_list[{mail_id, from_mail, subject}]; GET /api/mails/{id}?email=… →
 * {subject, text, html}. Mã 6 số lấy ở tiêu đề, không có thì ở nội dung. PIN (nếu hộp thư có khoá) gửi kèm epin.
 */
public final class TempMailPlusInbox implements OtpMailbox {
    private static final String API = "https://tempmail.plus/api/mails";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private static final Pattern CODE = Pattern.compile("(?<![0-9])([0-9]{6})(?![0-9])");

    private final String email;
    private final String pin;
    private volatile String lastError;

    public TempMailPlusInbox(String email, String pin) {
        this.email = email.trim();
        this.pin = pin == null || pin.isBlank() ? null : pin.trim();
    }

    /** Link hộp thư là tempmail.plus. */
    public static boolean matches(String otpUrl) {
        if (otpUrl == null) return false;
        try {
            String host = URI.create(otpUrl.trim()).getHost();
            return host != null && host.toLowerCase().endsWith("tempmail.plus");
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public Set<String> snapshot() {
        Set<String> ids = new LinkedHashSet<>();
        try {
            for (Object m : Json.list(get(API + "?email=" + enc(email) + "&limit=20"), "mail_list")) ids.add(String.valueOf(Json.path(m, "mail_id")));
            lastError = null;
        } catch (Exception e) {
            lastError = e.getMessage();
        }
        return ids;
    }

    @Override
    public String newCode(Set<String> before) {
        try {
            for (Object m : Json.list(get(API + "?email=" + enc(email) + "&limit=20"), "mail_list")) {
                String id = String.valueOf(Json.path(m, "mail_id"));
                if (before.contains(id)) continue;
                String code = code(Json.str(m, "subject"));
                if (code == null) {
                    Object full = get(API + "/" + enc(id) + "?email=" + enc(email));
                    code = code(Json.str(full, "subject"));
                    if (code == null) code = code(Json.str(full, "text"));
                    if (code == null) code = code(strip(Json.str(full, "html")));
                }
                if (code != null) return code;
            }
            lastError = null;
        } catch (Exception e) {
            lastError = e.getMessage();
        }
        return null;
    }

    static String code(String s) {
        if (s == null) return null;
        Matcher m = CODE.matcher(s);
        return m.find() ? m.group(1) : null;
    }

    private static String strip(String html) {
        return html == null ? null : html.replaceAll("(?s)<style.*?</style>", " ").replaceAll("<[^>]+>", " ").replaceAll("&nbsp;", " ");
    }

    /** Đọc không PIN trước; hộp thư có khoá (result=false) thì thử lại kèm epin = cột mật khẩu bên bán gửi. */
    private Object get(String url) throws Exception {
        Object o = fetch(url);
        if (Boolean.FALSE.equals(Json.path(o, "result")) && pin != null) o = fetch(url + "&epin=" + enc(pin));
        if (Boolean.FALSE.equals(Json.path(o, "result"))) throw new java.io.IOException("tempmail.plus từ chối đọc hộp thư (hộp thư có PIN?)");
        return o;
    }

    private static Object fetch(String url) throws Exception {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                .header("User-Agent", "Mozilla/5.0").GET().build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() / 100 != 2) throw new java.io.IOException("tempmail.plus trả HTTP " + r.statusCode());
        return Json.parse(r.body());
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    @Override
    public String describe() {
        return "hộp thư tempmail.plus " + email;
    }

    @Override
    public String lastError() {
        return lastError;
    }
}
