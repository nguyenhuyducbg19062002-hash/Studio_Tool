package ark.service.veo;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import ark.integration.byteplus.Json;

/**
 * Chrome thường (không phải Chrome tự động hoá) mở bằng tiến trình chrome.exe + cổng DevTools, như profileManager.js của
 * Vidora: Google cho đăng nhập trên Chrome này (Chrome do Selenium điều khiển hay bị báo "trình duyệt không an toàn").
 * App đọc cookie / điền form qua giao thức DevTools (WebSocket).
 */
public final class ChromeCdp implements AutoCloseable {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    private final Process process;
    private final int port;

    private ChromeCdp(Process process, int port) {
        this.process = process;
        this.port = port;
    }

    public Process process() {
        return process;
    }

    public boolean alive() {
        if (process == null) { // Chrome gắn vào (không do app mở): thử vài lần, tránh báo "chết" nhầm khi Chrome bận → mở lại thừa
            for (int i = 0; i < 3; i++) {
                if (getJson("/json/version") != null) return true;
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            return false;
        }
        return process.isAlive();
    }

    /**
     * Gắn vào Chrome đang chạy với hồ sơ này (đã mở cổng DevTools, ghi trong DevToolsActivePort) – vd Chrome người dùng
     * đang dùng để đăng nhập / cài extension. null nếu không có Chrome nào như vậy.
     */
    public static ChromeCdp attach(Path profileDir) {
        try {
            Path portFile = profileDir.resolve("DevToolsActivePort");
            if (!Files.isRegularFile(portFile)) return null;
            String first = Files.readString(portFile).trim().split("\\R")[0].trim();
            if (!first.matches("\\d+")) return null;
            ChromeCdp c = new ChromeCdp(null, Integer.parseInt(first));
            return c.getJson("/json/version") != null ? c : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** chrome.exe trên máy (Chrome, không có thì Edge); null nếu không có. */
    public static Path findBrowser() {
        List<Path> c = new ArrayList<>();
        for (String env : new String[] {"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"}) {
            String base = System.getenv(env);
            if (base != null) c.add(Path.of(base, "Google", "Chrome", "Application", "chrome.exe"));
        }
        c.add(Path.of("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"));
        for (String env : new String[] {"ProgramFiles(x86)", "ProgramFiles"}) {
            String base = System.getenv(env);
            if (base != null) c.add(Path.of(base, "Microsoft", "Edge", "Application", "msedge.exe"));
        }
        for (Path p : c) if (Files.isRegularFile(p)) return p;
        return null;
    }

    /**
     * Mở Chrome với hồ sơ riêng.
     *
     * @param debug true = bật cổng DevTools (để app đọc cookie / điền form); false = Chrome thường để người dùng dùng
     */
    public static ChromeCdp launch(Path profileDir, String url, String proxy, boolean debug) throws IOException, InterruptedException {
        return launch(profileDir, url, proxy, debug, false);
    }

    /** offscreen = cửa sổ nằm ngoài màn hình (tự lấy cookie ngầm, người dùng không thấy). */
    public static ChromeCdp launch(Path profileDir, String url, String proxy, boolean debug, boolean offscreen) throws IOException, InterruptedException {
        Path exe = findBrowser();
        if (exe == null) throw new IllegalStateException("Không tìm thấy Google Chrome (hoặc Edge) trên máy – cài Google Chrome rồi thử lại");
        Files.createDirectories(profileDir);
        ChromeLauncher.killProfile(profileDir); // Chrome cũ còn giữ đúng hồ sơ này (không đụng hồ sơ khác)
        Path portFile = profileDir.resolve("DevToolsActivePort");
        for (String lock : new String[] {"SingletonLock", "SingletonSocket", "DevToolsActivePort"}) Files.deleteIfExists(profileDir.resolve(lock));
        cleanExit(profileDir);
        List<String> args = new ArrayList<>(List.of(exe.toString(), "--user-data-dir=" + profileDir.toAbsolutePath(), "--profile-directory=Default",
                "--disable-blink-features=AutomationControlled", "--no-first-run", "--no-default-browser-check",
                "--disable-search-engine-choice-screen",
                "--disable-features=Translate,OptimizationGuideModelDownloading,OptimizationHintsUI,PrivacySandboxSettings4",
                "--disable-session-crashed-bubble", "--hide-crash-restore-bubble", "--password-store=basic",
                "--lang=vi-VN,vi,en-US,en", "--window-size=1200,850"));
        if (debug) args.add("--remote-debugging-port=0");
        // Cửa sổ cho người dùng (đăng nhập / Mở Chrome) luôn ở màn hình chính: không đặt thì Chrome mở lại chỗ đã lưu – có thể
        // là -32000 (lần tự lấy cookie ngầm) hoặc màn hình phụ → chia sẻ màn hình không thấy ô đăng nhập (09/12/2026)
        args.add(offscreen ? "--window-position=-32000,-32000" : "--window-position=80,60");
        if (proxy != null && !proxy.isBlank()) args.add("--proxy-server=" + (proxy.contains("://") ? proxy : "http://" + proxy));
        args.add(url);
        Process p = new ProcessBuilder(args).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (!debug) return new ChromeCdp(p, 0);
        for (int i = 0; i < 100; i++) { // Chrome ghi cổng DevTools đã chọn vào DevToolsActivePort
            if (Files.isRegularFile(portFile)) {
                String first = Files.readString(portFile).trim().split("\\R")[0].trim();
                if (first.matches("\\d+")) return new ChromeCdp(p, Integer.parseInt(first));
            }
            if (!p.isAlive()) throw new IllegalStateException("Chrome tắt ngay khi mở (hồ sơ đang bị Chrome khác dùng?)");
            Thread.sleep(150);
        }
        p.destroy();
        throw new IllegalStateException("Chrome không mở cổng DevTools");
    }

    /** Đánh dấu Chrome đã tắt bình thường (không hiện "Khôi phục trang?"). */
    private static void cleanExit(Path profileDir) {
        Path prefs = profileDir.resolve("Default").resolve("Preferences");
        try {
            if (!Files.isRegularFile(prefs)) return;
            String s = Files.readString(prefs, StandardCharsets.UTF_8);
            s = s.replace("\"exit_type\":\"Crashed\"", "\"exit_type\":\"Normal\"").replace("\"exited_cleanly\":false", "\"exited_cleanly\":true");
            // vị trí cửa sổ đã lưu có thể ngoài màn hình / màn hình phụ → đặt lại ở màn hình chính (JSON vẫn hợp lệ)
            s = s.replaceAll("\"window_placement\":\\{[^{}]*\\}", "\"window_placement\":{\"bottom\":910,\"left\":80,\"maximized\":false,"
                    + "\"right\":1280,\"top\":60}");
            Files.writeString(prefs, s, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // không quan trọng
        }
    }

    /** Các tab trang đang mở: {url, webSocketDebuggerUrl}. */
    public List<Map<String, Object>> pages() {
        List<Map<String, Object>> out = new ArrayList<>();
        Object list = getJson("/json");
        if (list instanceof List<?> l) {
            for (Object t : l) {
                if (!"page".equals(Json.str(t, "type")) || Json.str(t, "webSocketDebuggerUrl") == null) continue;
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", Json.str(t, "id"));
                m.put("url", String.valueOf(Json.str(t, "url")));
                m.put("ws", Json.str(t, "webSocketDebuggerUrl"));
                out.add(m);
            }
        }
        return out;
    }

    /** Kết nối mức trình duyệt (đọc cookie mọi miền, đóng Chrome). */
    public Session browser() throws Exception {
        String ws = Json.str(getJson("/json/version"), "webSocketDebuggerUrl");
        if (ws == null) throw new IOException("Chrome chưa sẵn sàng DevTools");
        return Session.connect(ws);
    }

    private Object getJson(String path) {
        try {
            HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .timeout(Duration.ofSeconds(3)).GET().build(), HttpResponse.BodyHandlers.ofString());
            return r.statusCode() == 200 ? Json.parse(r.body()) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Đóng Chrome êm (Browser.close), không được thì tắt tiến trình. */
    @Override
    public void close() {
        if (process == null) { // Chrome gắn vào: chỉ đóng êm qua DevTools
            try (Session s = browser()) {
                s.send("Browser.close", Map.of());
            } catch (Exception ignored) {
                // đã tắt
            }
            return;
        }
        if (!process.isAlive()) return;
        if (port > 0) {
            try (Session s = browser()) {
                s.send("Browser.close", Map.of());
            } catch (Exception ignored) {
                // tắt cứng bên dưới
            }
        }
        try {
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Một kết nối WebSocket DevTools: gửi lệnh, chờ kết quả theo id. */
    public static final class Session implements AutoCloseable {
        private final WebSocket ws;
        private final Map<Integer, CompletableFuture<Object>> pending = new ConcurrentHashMap<>();
        private final AtomicInteger ids = new AtomicInteger();

        private Session(WebSocket ws) {
            this.ws = ws;
        }

        public static Session connect(String url) throws Exception {
            Session[] holder = new Session[1];
            StringBuilder buf = new StringBuilder();
            WebSocket ws = HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5)).buildAsync(URI.create(url), new WebSocket.Listener() {
                @Override
                public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
                    buf.append(data);
                    if (last) {
                        String msg = buf.toString();
                        buf.setLength(0);
                        if (holder[0] != null) holder[0].receive(msg);
                    }
                    w.request(1);
                    return null;
                }
            }).get(8, TimeUnit.SECONDS);
            holder[0] = new Session(ws);
            return holder[0];
        }

        private void receive(String msg) {
            try {
                Object o = Json.parse(msg);
                Object id = Json.path(o, "id");
                if (!(id instanceof Number n)) return;
                CompletableFuture<Object> f = pending.remove(n.intValue());
                if (f == null) return;
                if (Json.path(o, "error") != null) f.completeExceptionally(new IOException("CDP: " + Json.str(o, "error", "message")));
                else f.complete(Json.path(o, "result"));
            } catch (RuntimeException ignored) {
                // tin nhắn sự kiện / không phải JSON
            }
        }

        /** Gửi lệnh DevTools và chờ kết quả (tối đa 10 giây). */
        public Object send(String method, Map<String, Object> params) throws Exception {
            return send(method, params, 10);
        }

        /** Gửi lệnh DevTools và chờ kết quả tối đa {@code seconds} giây. */
        public Object send(String method, Map<String, Object> params, int seconds) throws Exception {
            int id = ids.incrementAndGet();
            CompletableFuture<Object> f = new CompletableFuture<>();
            pending.put(id, f);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("method", method);
            m.put("params", params);
            ws.sendText(Json.write(m), true).get(5, TimeUnit.SECONDS);
            return f.get(seconds, TimeUnit.SECONDS);
        }

        /** Chạy JS trên trang, trả về giá trị (returnByValue). */
        public Object eval(String js) throws Exception {
            Object r = send("Runtime.evaluate", Map.of("expression", js, "returnByValue", true, "awaitPromise", true));
            return Json.path(r, "result", "value");
        }

        /** Chạy JS trên trang (chờ tối đa {@code seconds} giây); lỗi JS ném IOException thay vì trả null. */
        public Object evalStrict(String js, int seconds) throws Exception {
            Object r = send("Runtime.evaluate", Map.of("expression", js, "returnByValue", true, "awaitPromise", true), seconds);
            if (Json.path(r, "exceptionDetails") != null) {
                String msg = Json.str(r, "exceptionDetails", "exception", "description");
                throw new IOException("JS: " + (msg != null ? msg : Json.str(r, "exceptionDetails", "text")));
            }
            return Json.path(r, "result", "value");
        }

        @Override
        public void close() {
            try {
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "").get(2, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                ws.abort();
            }
        }
    }
}
