package ark.integration.likemmo;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

import ark.integration.byteplus.Json;
import lombok.extern.slf4j.Slf4j;

/**
 * Đọc mã từ hộp thư Hotmail / Outlook qua API likemmo (https://likemmo.tech/docs) – không cần mở web, không cần key.
 *
 * <p>{@code POST /api/v1/read-mail} nhận tối đa 500 tài khoản một lần ({@code "email|pass|refresh_token|client_id"}), trả
 * {@code results[]} cùng thứ tự: status ok / empty / error, {@code code} mới nhất, {@code messages[]} mới nhất trước.
 * Giới hạn 60 lần/phút/IP → app tự giãn ({@link #MAX_PER_MINUTE}) và <b>gom</b> các lần đọc lẻ gần nhau (nhiều tài khoản cùng
 * chờ mã) thành một lần gọi. Chế độ {@code graph} trước (likemmo khuyên), tài khoản lỗi thì thử lại một lần bằng {@code oauth}.
 */
@Slf4j
@Component
public class LikemmoClient {
    public static final String READ_MAIL = "https://likemmo.tech/api/v1/read-mail";
    /** likemmo cho 60 lần/phút/IP – chừa lại một ít. */
    static final int MAX_PER_MINUTE = 50;
    static final int MAX_BATCH = 500;
    /** Các lần đọc lẻ tới trong khoảng này được gom chung một lần gọi. */
    static final long COALESCE_MS = 400;

    /** Một hộp thư Hotmail / Outlook. */
    public record MailAccount(String email, String password, String refreshToken, String clientId) {
        String line() {
            return nz(email) + "|" + nz(password) + "|" + nz(refreshToken) + "|" + nz(clientId);
        }

        private static String nz(String s) {
            return s == null ? "" : s.trim();
        }
    }

    /** Một thư: người gửi, tiêu đề, mã đọc được (có thể null). */
    public record Mail(String from, String subject, String code) {}

    /** Kết quả đọc một hộp thư. status: ok / empty / error. */
    public record Result(String email, String status, String code, List<Mail> messages, String error) {
        public boolean failed() {
            return "error".equals(status);
        }
    }

    private final HttpClient http;
    private final String url;
    private final Deque<Long> calls = new ArrayDeque<>();
    private final List<Pending> pending = new ArrayList<>();
    private boolean flushScheduled;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "likemmo-batch");
        t.setDaemon(true);
        return t;
    });

    private record Pending(MailAccount account, CompletableFuture<Result> future) {}

    public LikemmoClient() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build(), READ_MAIL);
    }

    LikemmoClient(HttpClient http, String url) {
        this.http = http;
        this.url = url;
    }

    /** Đọc một hộp thư; các lần gọi gần nhau của nhiều tài khoản được gom thành một lần gửi likemmo. */
    public Result read(MailAccount account) throws IOException {
        CompletableFuture<Result> f = new CompletableFuture<>();
        synchronized (pending) {
            pending.add(new Pending(account, f));
            if (!flushScheduled) {
                flushScheduled = true;
                timer.schedule(this::flush, COALESCE_MS, TimeUnit.MILLISECONDS);
            }
        }
        try {
            return f.get(120, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
            throw e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
        } catch (Exception e) {
            throw new IOException("likemmo: hết thời gian chờ đọc hộp thư " + account.email(), e);
        }
    }

    private void flush() {
        List<Pending> batch;
        synchronized (pending) {
            batch = new ArrayList<>(pending);
            pending.clear();
            flushScheduled = false;
        }
        if (batch.isEmpty()) return;
        // trùng email (cùng tài khoản hỏi 2 lần) → gửi một lần
        Map<String, MailAccount> unique = new LinkedHashMap<>();
        for (Pending p : batch) unique.putIfAbsent(key(p.account()), p.account());
        try {
            Map<String, Result> byEmail = new LinkedHashMap<>();
            for (Result r : readAll(new ArrayList<>(unique.values()))) byEmail.put(r.email() == null ? "" : r.email().toLowerCase(), r);
            for (Pending p : batch) {
                Result r = byEmail.get(key(p.account()));
                p.future().complete(r != null ? r : new Result(p.account().email(), "error", null, List.of(), "likemmo không trả kết quả cho hộp thư này"));
            }
        } catch (Exception e) {
            for (Pending p : batch) p.future().completeExceptionally(e);
        }
    }

    private static String key(MailAccount a) {
        return a.email() == null ? "" : a.email().trim().toLowerCase();
    }

    /** Đọc nhiều hộp thư (chia lô 500); hộp lỗi ở chế độ graph thì thử lại bằng oauth. Kết quả cùng thứ tự đầu vào. */
    public List<Result> readAll(List<MailAccount> accounts) throws IOException {
        List<Result> out = new ArrayList<>();
        for (int i = 0; i < accounts.size(); i += MAX_BATCH) {
            List<MailAccount> part = accounts.subList(i, Math.min(accounts.size(), i + MAX_BATCH));
            List<Result> got = post("graph", part);
            List<Integer> retry = new ArrayList<>();
            for (int k = 0; k < got.size(); k++) if (got.get(k).failed()) retry.add(k);
            if (!retry.isEmpty()) {
                List<MailAccount> again = new ArrayList<>();
                for (int k : retry) again.add(part.get(k));
                List<Result> second = post("oauth", again);
                for (int j = 0; j < retry.size() && j < second.size(); j++) {
                    if (!second.get(j).failed()) got.set(retry.get(j), second.get(j));
                }
            }
            out.addAll(got);
        }
        return out;
    }

    private List<Result> post(String mode, List<MailAccount> accounts) throws IOException {
        List<String> lines = new ArrayList<>();
        for (MailAccount a : accounts) lines.add(a.line());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mode", mode);
        body.put("accounts", lines);
        for (int attempt = 1; ; attempt++) {
            throttle();
            HttpResponse<String> r;
            try {
                r = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(90))
                        .header("Content-Type", "application/json").header("Accept", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(Json.write(body))).build(), HttpResponse.BodyHandlers.ofString());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("likemmo: bị dừng", e);
            }
            if (r.statusCode() == 429 && attempt < 4) { // quá 60 lần/phút → chờ rồi thử lại
                sleep(15_000L * attempt);
                continue;
            }
            if (r.statusCode() / 100 != 2) {
                String err = null;
                try {
                    err = Json.str(Json.parse(r.body()), "error");
                } catch (Exception ignored) {
                    // thân không phải JSON
                }
                throw new IOException("likemmo trả HTTP " + r.statusCode() + (err != null ? ": " + err : ""));
            }
            return parse(r.body(), accounts);
        }
    }

    /** Đọc thân trả lời {success, results[]}; thiếu phần tử thì coi như lỗi cho hộp đó. */
    public static List<Result> parse(String json, List<MailAccount> asked) throws IOException {
        Object root = Json.parse(json);
        if (Boolean.FALSE.equals(Json.path(root, "success"))) {
            throw new IOException("likemmo báo lỗi: " + String.valueOf(Json.str(root, "error")));
        }
        List<?> results = Json.list(root, "results");
        List<Result> out = new ArrayList<>();
        for (int i = 0; i < asked.size(); i++) {
            Object x = i < results.size() ? results.get(i) : null;
            if (x == null) {
                out.add(new Result(asked.get(i).email(), "error", null, List.of(), "likemmo không trả kết quả"));
                continue;
            }
            List<Mail> mails = new ArrayList<>();
            for (Object m : Json.list(x, "messages")) {
                mails.add(new Mail(Json.str(m, "from"), Json.str(m, "subject"), Json.str(m, "extractedCode", "code")));
            }
            String email = Json.str(x, "email");
            out.add(new Result(email != null ? email : asked.get(i).email(), String.valueOf(Json.str(x, "status")),
                    Json.str(x, "code"), mails, Json.str(x, "error")));
        }
        return out;
    }

    /** Giữ dưới {@link #MAX_PER_MINUTE} lần gọi trong 60 giây gần nhất. */
    private void throttle() {
        while (true) {
            long wait;
            synchronized (calls) {
                long now = System.currentTimeMillis();
                while (!calls.isEmpty() && now - calls.peekFirst() >= 60_000L) calls.pollFirst();
                if (calls.size() < MAX_PER_MINUTE) {
                    calls.addLast(now);
                    return;
                }
                wait = 60_000L - (now - calls.peekFirst()) + 50;
            }
            sleep(wait);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
