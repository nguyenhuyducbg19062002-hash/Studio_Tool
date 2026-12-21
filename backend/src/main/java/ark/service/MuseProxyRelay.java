package ark.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import lombok.extern.slf4j.Slf4j;

/**
 * Proxy riêng cho từng tài khoản Muse (21/12/2026). Chrome nhận {@code --proxy-server=host:cổng} nhưng KHÔNG nhận
 * user:mật khẩu, nên proxy có mật khẩu đi qua một cổng chuyển tiếp trên máy (127.0.0.1): Chrome nối vào cổng này, app gắn
 * {@code Proxy-Authorization} rồi chuyển tiếp nguyên vẹn sang proxy thật (CONNECT cho https, chuyển tiếp byte 2 chiều).
 *
 * <p>Nhận các kiểu bên bán hay gửi: {@code host:port}, {@code host:port:user:pass}, {@code user:pass@host:port},
 * có thể kèm {@code http://} / {@code socks5://} (socks5 chỉ dùng được khi không có mật khẩu).
 */
@Slf4j
public final class MuseProxyRelay {
    private static final Pattern URL_FORM = Pattern.compile("^(?:(https?|socks5h?)://)?(?:([^:@\\s]+):([^@\\s]+)@)?([A-Za-z0-9.-]+):(\\d{2,5})/?$");
    private static final Pattern COLON_FORM = Pattern.compile("^(?:(https?|socks5h?)://)?([A-Za-z0-9.-]+):(\\d{2,5}):([^:\\s]+):(\\S+)$");

    /** Proxy đã tách: scheme (http / socks5), host, port, user, pass (null nếu không có). */
    public record Spec(String scheme, String host, int port, String user, String pass) {
        public boolean hasAuth() {
            return user != null && !user.isEmpty();
        }

        /** Dạng hiển thị, giấu mật khẩu. */
        public String display() {
            return (hasAuth() ? user + ":***@" : "") + host + ":" + port;
        }
    }

    private MuseProxyRelay() {}

    /** Có phải chuỗi proxy không (để tách khỏi email / link OTP / cookie khi dán). */
    public static boolean looks(String s) {
        return parse(s) != null;
    }

    public static Spec parse(String s) {
        if (s == null) return null;
        String v = s.trim();
        if (v.isEmpty() || v.contains(" ")) return null;
        Matcher c = COLON_FORM.matcher(v);
        if (c.matches()) return spec(c.group(1), c.group(2), c.group(3), c.group(4), c.group(5));
        Matcher u = URL_FORM.matcher(v);
        if (u.matches()) return spec(u.group(1), u.group(4), u.group(5), u.group(2), u.group(3));
        return null;
    }

    private static Spec spec(String scheme, String host, String port, String user, String pass) {
        int p = Integer.parseInt(port);
        if (p < 1 || p > 65535 || !host.contains(".") && !host.equalsIgnoreCase("localhost")) return null;
        String sc = scheme == null ? "http" : scheme.toLowerCase().startsWith("socks") ? "socks5" : "http";
        return new Spec(sc, host, p, user, pass);
    }

    private static final Map<String, Relay> RELAYS = new ConcurrentHashMap<>();

    /**
     * Giá trị cho {@code --proxy-server} của Chrome: proxy không mật khẩu dùng thẳng; có mật khẩu (http) thì mở cổng chuyển
     * tiếp trên máy (mỗi proxy một cổng, dùng lại giữa các lần mở Chrome). null nếu chuỗi không phải proxy.
     */
    public static String chromeArg(String proxy) throws IOException {
        Spec s = parse(proxy);
        if (s == null) return null;
        if (!s.hasAuth()) return s.scheme() + "://" + s.host() + ":" + s.port();
        if (!"http".equals(s.scheme())) throw new IOException("Proxy socks5 có mật khẩu chưa hỗ trợ – dùng proxy http (host:cổng:user:pass)");
        String key = s.host() + ":" + s.port() + ":" + s.user() + ":" + s.pass();
        Relay r = RELAYS.get(key);
        if (r == null || r.server.isClosed()) {
            r = new Relay(s);
            RELAYS.put(key, r);
        }
        return "http://127.0.0.1:" + r.server.getLocalPort();
    }

    /** Cổng chuyển tiếp: mỗi kết nối Chrome → một kết nối tới proxy thật, gắn Proxy-Authorization vào dòng yêu cầu đầu. */
    private static final class Relay {
        final ServerSocket server;
        final Spec spec;
        final String auth;

        Relay(Spec spec) throws IOException {
            this.spec = spec;
            this.auth = "Basic " + Base64.getEncoder().encodeToString((spec.user() + ":" + spec.pass()).getBytes(StandardCharsets.UTF_8));
            this.server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
            Thread t = new Thread(this::loop, "muse-proxy-" + server.getLocalPort());
            t.setDaemon(true);
            t.start();
            log.info("Muse proxy: cổng chuyển tiếp 127.0.0.1:{} → {}", server.getLocalPort(), spec.display());
        }

        private void loop() {
            while (!server.isClosed()) {
                try {
                    Socket c = server.accept();
                    Thread t = new Thread(() -> handle(c), "muse-proxy-conn");
                    t.setDaemon(true);
                    t.start();
                } catch (IOException e) {
                    if (!server.isClosed()) log.debug("Muse proxy accept: {}", e.toString());
                }
            }
        }

        private void handle(Socket client) {
            try (client; Socket up = new Socket(spec.host(), spec.port())) {
                client.setTcpNoDelay(true);
                up.setTcpNoDelay(true);
                InputStream cin = client.getInputStream();
                byte[] head = readHead(cin);
                if (head == null) return;
                String h = new String(head, StandardCharsets.ISO_8859_1);
                // bỏ Proxy-Authorization cũ (nếu có), chèn của mình ngay sau dòng yêu cầu
                StringBuilder out = new StringBuilder();
                String[] lines = h.split("\r\n", -1);
                out.append(lines[0]).append("\r\n").append("Proxy-Authorization: ").append(auth).append("\r\n");
                boolean connect = lines[0].regionMatches(true, 0, "CONNECT ", 0, 8);
                if (!connect) out.append("Connection: close\r\nProxy-Connection: close\r\n"); // mỗi yêu cầu http một kết nối (mới gắn được mật khẩu)
                for (int i = 1; i < lines.length; i++) {
                    if (lines[i].isEmpty()) continue;
                    if (lines[i].regionMatches(true, 0, "Proxy-Authorization:", 0, 20)) continue;
                    if (!connect && (lines[i].regionMatches(true, 0, "Connection:", 0, 11)
                            || lines[i].regionMatches(true, 0, "Proxy-Connection:", 0, 17))) continue;
                    out.append(lines[i]).append("\r\n");
                }
                out.append("\r\n");
                OutputStream uout = up.getOutputStream();
                uout.write(out.toString().getBytes(StandardCharsets.ISO_8859_1));
                uout.flush();
                Thread back = new Thread(() -> pipe(up, client), "muse-proxy-back");
                back.setDaemon(true);
                back.start();
                pipe(client, up);
                back.join(60_000);
            } catch (Exception e) {
                log.debug("Muse proxy conn: {}", e.toString());
            }
        }

        /** Đọc phần đầu yêu cầu tới hết dòng trống (tối đa 64 KB). */
        private static byte[] readHead(InputStream in) throws IOException {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            int state = 0;
            while (b.size() < 65536) {
                int x = in.read();
                if (x < 0) return null;
                b.write(x);
                state = (x == '\r' && (state == 0 || state == 2)) ? state + 1 : (x == '\n' && (state == 1 || state == 3)) ? state + 1 : 0;
                if (state == 4) return b.toByteArray();
            }
            return null;
        }

        private static void pipe(Socket from, Socket to) {
            byte[] buf = new byte[16384];
            try {
                InputStream in = from.getInputStream();
                OutputStream out = to.getOutputStream();
                int n;
                while ((n = in.read(buf)) >= 0) {
                    out.write(buf, 0, n);
                    out.flush();
                }
            } catch (IOException ignored) {
                // một chiều đóng
            } finally {
                try {
                    to.shutdownOutput();
                } catch (IOException ignored) {
                    // đã đóng
                }
            }
        }
    }
}
