package ark.integration.flow;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ark.integration.byteplus.Json;

/**
 * Gọi Google Flow giống trình duyệt (theo utils.js của Vidora):
 * <ul>
 * <li>{@link #openSession}: GET trang Flow bằng cookie → đọc at / fsid / bl;</li>
 * <li>{@link #rpc}: POST /_/AiSandboxAngularFrontend/data/batchexecute (f.req + at) → đọc khung "wrb.fr" của RPC.</li>
 * </ul>
 * Cookie mới Google gửi về (Set-Cookie) được gộp vào session. Không ghi log cookie / token.
 */
public class FlowClient {
    public static final String DEFAULT_BASE_URL = "https://flow.google.com";
    /** Project mặc định Google trả cho tài khoản chưa có project – không dùng để tạo video. */
    static final String PLACEHOLDER_PROJECT = "4fa70453-5c2f-41da-937f-e1e5aae80c27";
    static final String FALLBACK_BL = "boq_labs-ai-sandbox-frontend_20261214.08_p0";

    private final String baseUrl;
    private final HttpClient http;

    public FlowClient(String baseUrl) {
        this(baseUrl, null);
    }

    /** @param proxy "host:port" hoặc "host:port:user:pass"; null / trống = không dùng proxy */
    public FlowClient(String baseUrl, String proxy) {
        this.baseUrl = (baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl).replaceAll("/+$", "");
        HttpClient.Builder b = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).followRedirects(HttpClient.Redirect.NEVER);
        String[] p = proxy == null ? new String[0] : proxy.trim().split(":");
        if (p.length >= 2) {
            b.proxy(java.net.ProxySelector.of(new java.net.InetSocketAddress(p[0].trim(), Integer.parseInt(p[1].trim()))));
            if (p.length >= 4) {
                String user = p[2], pass = p[3];
                b.authenticator(new java.net.Authenticator() {
                    @Override
                    protected java.net.PasswordAuthentication getPasswordAuthentication() {
                        return getRequestorType() == RequestorType.PROXY ? new java.net.PasswordAuthentication(user, pass.toCharArray()) : null;
                    }
                });
            }
        }
        this.http = b.build();
    }

    public String baseUrl() {
        return baseUrl;
    }

    // ---------- phiên ----------

    /**
     * Mở phiên Flow từ cookie.
     *
     * @throws FlowException code "401" nếu cookie hết hạn (Google chuyển sang trang đăng nhập / không có token)
     */
    public FlowSession openSession(String cookie, String userPrefix, String knownProjectId) throws IOException, InterruptedException {
        String prefix = userPrefix == null ? "" : userPrefix;
        String c = cookie;
        String url = baseUrl + prefix + "/?pli=1";
        HttpResponse<String> res = null;
        for (int hop = 0; hop < 6; hop++) {
            HttpRequest req = base(URI.create(url), c).header("Referer", baseUrl + prefix + "/").GET().timeout(Duration.ofSeconds(60)).build();
            res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            c = mergeCookies(c, res.headers().allValues("set-cookie"));
            int s = res.statusCode();
            if (s < 300 || s >= 400) break;
            String loc = res.headers().firstValue("location").orElse("");
            if (loc.contains("accounts.google.com")) throw new FlowException("401", 401, "Cookie hết hạn – Google chuyển sang trang đăng nhập");
            url = URI.create(url).resolve(loc).toString();
        }
        if (res.statusCode() == 401 || res.statusCode() == 403) {
            throw new FlowException("401", res.statusCode(), "Google Flow từ chối cookie (HTTP " + res.statusCode() + ")");
        }
        if (res.statusCode() >= 400) throw new FlowException("HTTP_" + res.statusCode(), res.statusCode(), "Không mở được trang Flow (HTTP " + res.statusCode() + ")");
        String html = res.body();
        String at = first(html, "\"SNlM0e\":\\s*\"([^\"]+)\"");
        if (at == null) throw new FlowException("401", 401, "Cookie hết hạn hoặc chưa đăng nhập Google Flow (trang không có token)");
        String fsid = first(html, "\"FdrFJe\":\\s*\"([^\"]+)\"");
        String bl = first(html, "\"cfb2h\":\\s*\"([^\"]+)\"");
        if (bl == null) bl = first(html, "\\\\\"cfb2h\\\\\":\\\\\"([^\\\\]+)\\\\\"");
        if (bl == null) {
            Matcher m = Pattern.compile("boq_[a-z0-9_-]+-frontend_\\d+\\.\\d+_p\\d+", Pattern.CASE_INSENSITIVE).matcher(html);
            bl = m.find() ? m.group() : FALLBACK_BL;
        }
        String project = knownProjectId;
        if (project == null || project.isBlank()) project = first(html, "href=\"https://flow\\.google\\.com/project/([a-zA-Z0-9-]+)");
        if (PLACEHOLDER_PROJECT.equals(project)) project = null;
        return new FlowSession(c, at, fsid, bl, prefix, project, Instant.now().plusSeconds(20 * 60));
    }

    /** Tạo project Flow mới (RPC jHPbke); trả về projectId. */
    public String createProject(FlowSession s) throws IOException, InterruptedException {
        String title = "Studio Tool " + java.time.LocalDateTime.now().toString().replace('T', ' ').substring(0, 16);
        Object r = rpc(s, "jHPbke", Json.write(List.of("projects/*", java.util.Arrays.asList(null, List.of(title)), java.util.Arrays.asList(null, 22))), null, "/");
        String id = r instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof String str ? str : null;
        if (id == null) {
            Matcher m = UUID.matcher(String.valueOf(r));
            if (m.find()) id = m.group();
        }
        if (id == null) throw new FlowException("NO_PROJECT", 0, "Google Flow không trả về mã project mới");
        return id;
    }

    /** Credit còn lại (RPC nzlxg). */
    /** Credit còn lại + lúc Google đặt lại credit (null nếu không có). */
    public record Credits(int credits, Instant resetAt) {}

    /** Số credit còn lại (xem {@link #creditInfo}). */
    public int credits(FlowSession s) throws IOException, InterruptedException {
        return creditInfo(s).credits();
    }

    /**
     * nzlxg trả [credit, gói, …, [giây đặt lại, nano]]. Hết credit Google để ô đầu null (đúng như menu tài khoản Flow ghi
     * "0 tín dụng Google Flow – Đặt lại lúc …").
     */
    public Credits creditInfo(FlowSession s) throws IOException, InterruptedException {
        Object r = rpc(s, "nzlxg", "[]", null, null);
        if (r instanceof List<?> l && !l.isEmpty()) {
            Instant reset = null;
            for (Object o : l) {
                if (o instanceof List<?> t && t.size() == 2 && t.get(0) instanceof Number sec && sec.longValue() > 1_600_000_000L) {
                    reset = Instant.ofEpochSecond(sec.longValue());
                }
            }
            Object first = l.get(0);
            if (first == null && l.size() >= 2) return new Credits(0, reset); // hết credit: Google để trống ô đầu
            try {
                return new Credits((int) Double.parseDouble(String.valueOf(first)), reset);
            } catch (NumberFormatException ignored) {
                // rơi xuống lỗi bên dưới
            }
        }
        String raw = Json.write(r);
        throw new FlowException("NO_CREDITS", 0, "Không đọc được credit từ Google Flow: " + (raw.length() > 300 ? raw.substring(0, 300) + "…" : raw));
    }

    // ---------- RPC ----------

    static final Pattern UUID = Pattern.compile("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}");

    /**
     * Gọi một RPC batchexecute.
     *
     * @param params     chuỗi JSON tham số bên trong (đã dựng sẵn)
     * @param projectId  project để làm source-path / Referer (null = project của session)
     * @param sourcePath ghi đè source-path (vd "/" khi tạo project); null = theo project
     * @return phần kết quả đã parse JSON của khung "wrb.fr"
     */
    public Object rpc(FlowSession s, String rpcId, String params, String projectId, String sourcePath)
            throws IOException, InterruptedException {
        String proj = projectId != null ? projectId : s.projectId();
        String prefix = s.userPrefix();
        String path = sourcePath != null ? prefix + sourcePath : prefix + (proj != null && !proj.isBlank() ? "/project/" + proj : "/");
        int reqId = ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999);
        String url = baseUrl + prefix + "/_/AiSandboxAngularFrontend/data/batchexecute?rpcids=" + rpcId + "&source-path=" + enc(path)
                + "&bl=" + enc(s.bl()) + "&f.sid=" + enc(s.fsid()) + "&hl=vi&_reqid=" + reqId + "&rt=c";
        String fReq = Json.write(List.of(List.of(java.util.Arrays.asList(rpcId, params, null, "generic"))));
        String body = "f.req=" + enc(fReq) + "&at=" + enc(s.at()) + "&";
        HttpRequest req = base(URI.create(url), s.cookie())
                .header("Content-Type", "application/x-www-form-urlencoded;charset=utf-8")
                .header("X-Same-Domain", "1")
                .header("Referer", baseUrl + prefix + (proj != null && !proj.isBlank() ? "/project/" + proj : "/"))
                .timeout(Duration.ofSeconds(120))
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        s.cookie(mergeCookies(s.cookie(), res.headers().allValues("set-cookie")));
        return readResponse(rpcId, res.statusCode(), res.body());
    }

    /** Đọc phản hồi batchexecute (theo executeFlowRpc + flowRpcResponse.js). */
    static Object readResponse(String rpcId, int status, String text) {
        if (status == 401 || Pattern.compile("\\[\\s*\\[\\s*\"er\"\\s*,\\s*null\\s*,\\s*null\\s*,\\s*null\\s*,\\s*null\\s*,\\s*401\\b").matcher(text).find()) {
            throw new FlowException("401", 401, "Cookie hết hạn hoặc không hợp lệ (401)");
        }
        if (status == 403 || status == 429 || status >= 500) {
            throw new FlowException("HTTP_" + status, status, "Google Flow HTTP " + status + " cho RPC " + rpcId);
        }
        RpcFrame f = readRpc(text, rpcId);
        if (f.hasResult) return f.payload;
        String code = FlowErrors.publicCode(text);
        if (code != null) {
            Matcher reason = Pattern.compile(Pattern.quote(code) + ";\\s*([A-Z0-9_]+)").matcher(text);
            throw new FlowException(code, status, "Google Flow Error: " + code + (reason.find() ? "; " + reason.group(1) : ""));
        }
        if (f.envelopeCode != null) {
            throw new FlowException("FLOW_RPC_E_" + f.envelopeCode, status, "Google Flow trả envelope e," + f.envelopeCode + " cho RPC " + rpcId);
        }
        throw new FlowException("FLOW_RPC_EMPTY", status, "Google Flow không trả kết quả cho RPC " + rpcId);
    }

    record RpcFrame(boolean hasResult, Object payload, Object envelopeCode) {}

    /** Tìm khung ["wrb.fr", rpcId, "&lt;json&gt;"] trong các dòng phản hồi; ghi nhận khung lỗi ["e", n…]. */
    static RpcFrame readRpc(String text, String rpcId) {
        Object envelope = null;
        for (String line : String.valueOf(text).split("\n")) {
            String t = line.trim();
            if (!t.startsWith("[")) continue;
            Object chunks;
            try {
                chunks = Json.parse(t);
            } catch (RuntimeException e) {
                continue;
            }
            if (!(chunks instanceof List<?> list)) continue;
            for (Object c : list) {
                if (!(c instanceof List<?> chunk) || chunk.isEmpty()) continue;
                if ("e".equals(chunk.get(0)) && chunk.size() > 1) envelope = chunk.get(1) instanceof Number n ? n.intValue() : chunk.get(1);
                if (!"wrb.fr".equals(chunk.get(0)) || chunk.size() < 3 || !rpcId.equals(chunk.get(1))) continue;
                Object payload = chunk.get(2);
                if (payload == null) continue;
                if (payload instanceof String str) {
                    try {
                        payload = Json.parse(str);
                    } catch (RuntimeException ignored) {
                        // giữ chuỗi
                    }
                }
                return new RpcFrame(true, payload, null);
            }
        }
        return new RpcFrame(false, null, envelope);
    }

    // ---------- HTTP ----------

    /** Header giống Chrome 159 trên Windows 11 (đúng như Chrome thật gửi lên Flow, ghi lại 16/12/2026 – cùng bản với Chrome lấy captcha). */
    private HttpRequest.Builder base(URI uri, String cookie) {
        HttpRequest.Builder b = HttpRequest.newBuilder(uri);
        for (Map.Entry<String, String> h : BROWSER_HEADERS.entrySet()) b.header(h.getKey(), h.getValue());
        b.header("Origin", baseUrl);
        if (cookie != null && !cookie.isBlank()) b.header("Cookie", cookie);
        return b;
    }

    public static final Map<String, String> BROWSER_HEADERS;

    static {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Accept", "*/*");
        h.put("Accept-Language", "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7");
        h.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36");
        h.put("Sec-Ch-Ua", "\"Google Chrome\";v=\"159\", \"Not/A)Brand\";v=\"8\", \"Chromium\";v=\"159\"");
        h.put("Sec-Ch-Ua-Mobile", "?0");
        h.put("Sec-Ch-Ua-Platform", "\"Windows\"");
        h.put("Sec-Ch-Ua-Platform-Version", "\"19.0.0\"");
        h.put("Sec-Ch-Ua-Arch", "\"x86\"");
        h.put("Sec-Ch-Ua-Bitness", "\"64\"");
        h.put("Sec-Fetch-Dest", "empty");
        h.put("Sec-Fetch-Mode", "cors");
        h.put("Sec-Fetch-Site", "same-origin");
        BROWSER_HEADERS = java.util.Collections.unmodifiableMap(h);
    }

    /** Gộp Set-Cookie vào chuỗi cookie hiện có (giữ thứ tự, thay giá trị trùng tên). */
    static String mergeCookies(String current, List<String> setCookies) {
        if (setCookies == null || setCookies.isEmpty()) return current;
        Map<String, String> map = new LinkedHashMap<>();
        if (current != null) {
            for (String p : current.split(";")) {
                int eq = p.indexOf('=');
                if (eq > 0) map.put(p.substring(0, eq).trim(), p.substring(eq + 1).trim());
            }
        }
        for (String sc : setCookies) {
            String firstPart = sc.split(";", 2)[0];
            int eq = firstPart.indexOf('=');
            if (eq <= 0) continue;
            String k = firstPart.substring(0, eq).trim();
            String v = firstPart.substring(eq + 1).trim();
            if (!k.isEmpty() && !v.isEmpty()) map.put(k, v);
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> e : map.entrySet()) {
            if (out.length() > 0) out.append("; ");
            out.append(e.getKey()).append('=').append(e.getValue());
        }
        return out.toString();
    }

    private static String first(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }
}
