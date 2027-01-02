package ark.service;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** BytePlus ModelArk giả trên 127.0.0.1: đếm số lần gửi clip, trả video giả. */
public final class FakeArkServer implements AutoCloseable {
    private final HttpServer http;
    /** "METHOD đường-dẫn" theo thứ tự nhận. */
    public final List<String> calls = new CopyOnWriteArrayList<>();
    /** Task → trạng thái; mặc định "running" tới khi test / người thử đổi {@link #done}. */
    private final Map<String, Boolean> tasks = new ConcurrentHashMap<>();
    public volatile boolean done;
    /** Mã HTTP trả cho lệnh gửi / lệnh hỏi (200 = bình thường). */
    public volatile int submitStatus = 200;
    /** Thân yêu cầu tạo video cuối cùng (ảnh kèm theo thì rút gọn). */
    public volatile String lastBody;
    /** Nội dung trả cho lệnh tạo video / ảnh thay câu bình thường (null = bình thường). */
    public volatile String submitBody;
    public volatile int pollStatus = 200;
    public volatile int downloadStatus = 200;
    public volatile long submitDelayMs;
    /** Trạng thái ghi đè cho mọi task (null = theo {@link #done}). */
    public volatile String taskStatus;
    /** Link video của từng task, khi không muốn link mặc định. */
    public final Map<String, String> videoUrls = new ConcurrentHashMap<>();

    public FakeArkServer(int port) throws IOException {
        http = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
        http.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "fake-ark");
            t.setDaemon(true);
            return t;
        }));
        http.createContext("/", this::handle);
        http.start();
    }

    public String url() {
        return "http://127.0.0.1:" + http.getAddress().getPort();
    }

    public long submits() {
        return calls.stream().filter(c -> c.startsWith("POST") && c.endsWith("/tasks")).count();
    }

    public long images() {
        return calls.stream().filter(c -> c.startsWith("POST") && c.endsWith("/images/generations")).count();
    }

    public long deletes() {
        return calls.stream().filter(c -> c.startsWith("DELETE")).count();
    }

    private void handle(HttpExchange x) throws IOException {
        try (x) {
            String sent = new String(x.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            String path = x.getRequestURI().getPath(), method = x.getRequestMethod();
            if (method.equals("POST") && path.endsWith("/tasks")) lastBody = sent.replaceAll("data:[^\"]+", "anh");
            long seq;
            synchronized (this) { // số thứ tự lượt gửi: hai lượt cùng lúc không trùng mã
                if (!method.equals("GET") || path.contains("/tasks")) calls.add(method + " " + path);
                seq = submits();
            }
            if (path.endsWith("/v.mp4") || path.endsWith("/i.jpeg")) {
                reply(x, downloadStatus, new byte[4096]);
            } else if (submitBody != null && method.equals("POST") && (path.endsWith("/tasks") || path.endsWith("/images/generations"))) {
                json(x, 200, submitBody);
            } else if (path.endsWith("/images/generations")) {
                pause();
                json(x, 200, "{\"data\":[{\"url\":\"" + url() + "/i.jpeg\",\"size\":\"1x1\"}]}");
            } else if (method.equals("POST") && path.endsWith("/tasks")) {
                pause();
                String id = "cgt-gia-" + seq;
                tasks.put(id, true); // như lỗi 5xx thật: có thể đã nhận dù trả lỗi
                json(x, submitStatus, submitStatus == 200 ? "{\"id\":\"" + id + "\"}" : "{\"error\":{\"code\":\"InternalServiceError\",\"message\":\"loi may chu gia\"}}");
            } else if (method.equals("GET") && path.contains("/tasks/")) {
                String id = path.substring(path.lastIndexOf('/') + 1);
                if (pollStatus != 200) json(x, pollStatus, "{\"error\":{\"code\":\"InternalServiceError\",\"message\":\"loi may chu gia\"}}");
                else json(x, 200, "{\"id\":\"" + id + "\",\"model\":\"gia\",\"status\":\"" + state()
                        + "\",\"error\":" + error() + ",\"content\":{\"video_url\":\"" + videoUrls.getOrDefault(id, url() + "/v.mp4") + "\"}}");
            } else if (method.equals("GET") && path.endsWith("/tasks")) {
                json(x, 200, "{\"items\":[" + String.join(",", tasks.keySet().stream().sorted().map(id -> "{\"id\":\"" + id
                        + "\",\"model\":\"gia\",\"status\":\"" + state() + "\",\"created_at\":" + System.currentTimeMillis() / 1000
                        + (done ? ",\"content\":{\"video_url\":\"" + url() + "/v.mp4\"}" : "") + "}").toList()) + "],\"total\":" + tasks.size() + "}");
            } else {
                json(x, 200, "{\"items\":[],\"total\":0}");
            }
        }
    }

    private String state() {
        return taskStatus != null ? taskStatus : done ? "succeeded" : "running";
    }

    private String error() {
        return "failed".equals(taskStatus) ? "{\"code\":\"InternalError\",\"message\":\"hong gia\"}" : "null";
    }

    private void pause() {
        try {
            Thread.sleep(submitDelayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void json(HttpExchange x, int status, String body) throws IOException {
        reply(x, status, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void reply(HttpExchange x, int status, byte[] b) throws IOException {
        x.sendResponseHeaders(status, b.length);
        x.getResponseBody().write(b);
    }

    @Override
    public void close() {
        http.stop(0);
    }
}
