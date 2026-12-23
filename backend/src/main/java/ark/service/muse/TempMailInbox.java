package ark.service.muse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import ark.integration.byteplus.Json;
import lombok.extern.slf4j.Slf4j;

/**
 * Hộp thư tạm do bên bán cấp (link dạng https://tuan89.site/?email=…): đọc API {@code /api/temp-mail/inbox} của chính trang đó.
 *
 * <p>Đọc thẳng từ app trước; DNS của máy không phân giải được (21/12/2026: VPN bật toàn máy) thì hỏi IP qua DNS công cộng;
 * vẫn không được thì nhờ Chrome của tài khoản đọc ({@link ChromeReader}: đi qua Urban VPN / proxy nên phân giải phía máy chủ VPN).
 */
@Slf4j
public final class TempMailInbox implements OtpMailbox {
    /** Đọc một URL JSON bằng Chrome của tài khoản (null = không có Chrome để nhờ). */
    @FunctionalInterface
    public interface ChromeReader {
        Object readJson(String url) throws Exception;
    }

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private static final String CRLF = "\r\n";

    private final String inbox;
    private final ChromeReader chrome;
    private volatile String lastError;

    public TempMailInbox(String inboxApi, ChromeReader chrome) {
        this.inbox = inboxApi;
        this.chrome = chrome;
    }

    /** Từ link hộp thư tạm (vd https://tuan89.site/?email=…) suy ra API đọc hộp thư cho {@code email}; link sai → null. */
    public static String inboxApi(String otpUrl, String email) {
        if (otpUrl == null || otpUrl.isBlank() || email == null) return null;
        try {
            URI u = URI.create(otpUrl.trim());
            if (u.getScheme() == null || u.getAuthority() == null) return null;
            return u.getScheme() + "://" + u.getAuthority() + "/api/temp-mail/inbox?email=" + URLEncoder.encode(email, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public Set<String> snapshot() {
        Set<String> ids = new HashSet<>();
        try {
            for (Object m : Json.list(fetch(), "messages")) {
                String id = Json.str(m, "id");
                if (id != null) ids.add(id);
            }
        } catch (Exception e) {
            lastError = e.getMessage(); // chưa đọc được, coi như rỗng
        }
        return ids;
    }

    @Override
    public String newCode(Set<String> before) {
        try {
            Object box = fetch();
            lastError = null;
            for (Object m : Json.list(box, "messages")) {
                String id = Json.str(m, "id");
                String code = Json.str(m, "otp_code");
                if (code != null && !code.isBlank() && (id == null || !before.contains(id))) return code.trim();
            }
        } catch (Exception e) {
            lastError = e.getMessage(); // thử lại vòng sau
        }
        return null;
    }

    @Override
    public String describe() {
        return "hộp thư " + inbox;
    }

    @Override
    public String lastError() {
        return lastError;
    }

    private Object fetch() throws Exception {
        try {
            HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(inbox)).timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "Mozilla/5.0").GET().build(), HttpResponse.BodyHandlers.ofString());
            return Json.parse(r.body());
        } catch (Exception direct) {
            try {
                return Json.parse(getViaPublicDns(inbox));
            } catch (Exception doh) {
                log.debug("Đọc hộp thư qua DNS công cộng lỗi: {}", doh.toString());
            }
            if (chrome == null) throw direct;
            return chrome.readJson(inbox);
        }
    }

    /**
     * GET https khi DNS của máy không phân giải được tên miền: hỏi IP qua DNS-over-HTTPS của Cloudflare (1.1.1.1, gọi bằng IP
     * nên không cần DNS), nối thẳng tới IP đó nhưng vẫn bắt tay TLS + kiểm chứng chỉ theo đúng tên miền.
     */
    static String getViaPublicDns(String url) throws Exception {
        URI u = URI.create(url);
        String host = u.getHost();
        int port = u.getPort() > 0 ? u.getPort() : 443;
        HttpResponse<String> dns = HTTP.send(HttpRequest.newBuilder(URI.create(
                        "https://1.1.1.1/dns-query?type=A&name=" + URLEncoder.encode(host, StandardCharsets.UTF_8)))
                .timeout(Duration.ofSeconds(10)).header("accept", "application/dns-json").GET().build(), HttpResponse.BodyHandlers.ofString());
        String ip = null;
        for (Object a : Json.list(Json.parse(dns.body()), "Answer")) {
            String d = Json.str(a, "data");
            if (d != null && d.matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) {
                ip = d;
                break;
            }
        }
        if (ip == null) throw new IOException("DNS công cộng không có IP cho " + host);
        java.net.Socket raw = new java.net.Socket();
        raw.connect(new java.net.InetSocketAddress(ip, port), 15_000);
        raw.setSoTimeout(20_000);
        javax.net.ssl.SSLSocket tls = (javax.net.ssl.SSLSocket) ((javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault())
                .createSocket(raw, host, port, true);
        javax.net.ssl.SSLParameters sp = tls.getSSLParameters();
        sp.setEndpointIdentificationAlgorithm("HTTPS"); // kiểm chứng chỉ theo tên miền
        sp.setServerNames(List.of(new javax.net.ssl.SNIHostName(host)));
        tls.setSSLParameters(sp);
        try (tls) {
            tls.startHandshake();
            String path = u.getRawPath() + (u.getRawQuery() != null ? "?" + u.getRawQuery() : "");
            String req = "GET " + path + " HTTP/1.1" + CRLF + "Host: " + host + CRLF + "User-Agent: Mozilla/5.0" + CRLF
                    + "Accept: application/json" + CRLF + "Accept-Encoding: identity" + CRLF + "Connection: close" + CRLF + CRLF;
            tls.getOutputStream().write(req.getBytes(StandardCharsets.ISO_8859_1));
            tls.getOutputStream().flush();
            return httpBody(tls.getInputStream().readAllBytes());
        }
    }

    /** Thân của một trả lời HTTP/1.1 thô (gỡ chunked nếu có), đọc theo byte rồi mới giải mã UTF-8. */
    static String httpBody(byte[] all) throws IOException {
        int sep = -1;
        for (int i = 0; i + 3 < all.length; i++) {
            if (all[i] == '\r' && all[i + 1] == '\n' && all[i + 2] == '\r' && all[i + 3] == '\n') {
                sep = i;
                break;
            }
        }
        if (sep < 0) throw new IOException("Hộp thư trả lời không đúng HTTP");
        String head = new String(all, 0, sep, StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
        int pos = sep + 4;
        if (!head.contains("transfer-encoding: chunked")) return new String(all, pos, all.length - pos, StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (pos < all.length) {
            int eol = pos;
            while (eol + 1 < all.length && !(all[eol] == '\r' && all[eol + 1] == '\n')) eol++;
            if (eol + 1 >= all.length) break;
            String sz = new String(all, pos, eol - pos, StandardCharsets.ISO_8859_1).trim();
            int semi = sz.indexOf(';');
            if (semi >= 0) sz = sz.substring(0, semi);
            int n;
            try {
                n = Integer.parseInt(sz, 16);
            } catch (NumberFormatException e) {
                break;
            }
            if (n == 0) break;
            int start = eol + 2;
            int take = Math.min(n, all.length - start);
            out.write(all, start, take);
            pos = start + take + 2;
        }
        return out.toString(StandardCharsets.UTF_8);
    }
}
