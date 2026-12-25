package ark.service.api888;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import ark.config.Config;
import ark.integration.api888.Api888Client;
import ark.integration.api888.Api888Exception;
import ark.integration.byteplus.Json;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Chia luồng 888API cho nhiều tài khoản và tự phân bổ lại.
 *
 * <p>Người dùng đặt TỔNG số luồng (vd 20) → chia đều cho các tài khoản đang chạy được (10 tài khoản → 2 luồng mỗi tài khoản;
 * 3 tài khoản → 7/7/6), tài khoản ghim số luồng riêng thì giữ đúng số đó. Mỗi ảnh / video lấy một "lượt" ({@link Lease}) của tài
 * khoản còn trống nhiều nhất, giữ tới khi xong. Tài khoản hết tiền / key sai → nghỉ, luồng của nó tự chia cho tài khoản khác và
 * việc chưa gửi đi sẽ lấy tài khoản khác; việc đã gửi vẫn hỏi tiến độ bằng đúng key cũ ({@link #attach}). Thêm tài khoản / nạp
 * tiền xong (app kiểm số dư định kỳ) → tài khoản vào lại vòng ngay, không cần dừng dự án. Ảnh và video đếm riêng.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Api888Pool {
    public enum Kind { IMAGE, VIDEO }

    /** Khoảng cách tối thiểu giữa hai lần gửi việc mới trên CÙNG một tài khoản. */
    static final long SUBMIT_GAP_MS = 2500;

    private final Api888Accounts accounts;
    private final Config config;

    /** Đang dùng theo tài khoản: [ảnh, video]. */
    private final Map<String, int[]> inUse = new HashMap<>();
    /** Tài khoản vừa bị 429: chờ tới lúc này mới gửi việc mới. */
    private final Map<String, Instant> busyUntil = new HashMap<>();
    private final Map<String, Long> lastSubmit = new HashMap<>();

    /** Một lượt đang giữ trên một tài khoản; nhớ {@link #release()} khi xong. */
    /** Dùng lại client (kết nối HTTP) theo địa chỉ + key – trước đây mỗi lượt tạo một HttpClient mới, không đóng (25/12/2026). */
    private final java.util.Map<String, Api888Client> clients = new java.util.concurrent.ConcurrentHashMap<>();

    Api888Client clientFor(String key) {
        String base = config.api888BaseUrl();
        return clients.computeIfAbsent(base + "|" + key, k -> new Api888Client(base, key));
    }

    public final class Lease implements AutoCloseable {
        private final String accountId;
        private final String name;
        private final String key;
        private final Kind kind;
        private boolean released;

        private Lease(Api888Accounts.Account a, Kind kind) {
            this.accountId = a.id;
            this.name = a.name;
            this.key = a.key;
            this.kind = kind;
        }

        public String accountId() {
            return accountId;
        }

        public String name() {
            return name;
        }

        public Api888Client client() {
            return clientFor(key);
        }

        public void release() {
            synchronized (Api888Pool.this) {
                if (released) return;
                released = true;
                int[] u = inUse.get(accountId);
                if (u != null && u[kind.ordinal()] > 0) u[kind.ordinal()]--;
                Api888Pool.this.notifyAll();
            }
        }

        @Override
        public void close() {
            release();
        }
    }

    // ---------- chia luồng ----------

    /** Tài khoản đang được chia luồng: bật, có key, không hết tiền / key sai. */
    static boolean active(Api888Accounts.Account a) {
        return a.enabled && a.key != null && !a.key.isBlank() && a.state == Api888Accounts.State.OK;
    }

    /**
     * Chia {@code total} luồng cho các tài khoản (0 = tự động {@link Api888Accounts#AUTO_PER_ACCOUNT} mỗi tài khoản). Tài khoản
     * ghim giữ số đã ghim; phần còn lại chia đều, dư thì tài khoản đầu danh sách nhận thêm 1.
     */
    public static Map<String, Integer> split(List<Api888Accounts.Account> list, int total) {
        Map<String, Integer> out = new LinkedHashMap<>();
        List<Api888Accounts.Account> act = list.stream().filter(Api888Pool::active).toList();
        int pinnedSum = 0;
        List<Api888Accounts.Account> free = new ArrayList<>();
        for (Api888Accounts.Account a : act) {
            if (a.pinned > 0) {
                out.put(a.id, a.pinned);
                pinnedSum += a.pinned;
            } else {
                free.add(a);
            }
        }
        if (!free.isEmpty()) {
            if (total <= 0) {
                for (Api888Accounts.Account a : free) out.put(a.id, Api888Accounts.AUTO_PER_ACCOUNT);
            } else {
                int rest = Math.max(0, total - pinnedSum);
                int base = rest / free.size(), extra = rest % free.size();
                for (int i = 0; i < free.size(); i++) out.put(free.get(i).id, base + (i < extra ? 1 : 0));
            }
        }
        for (Api888Accounts.Account a : list) out.putIfAbsent(a.id, 0);
        return out;
    }

    public synchronized Map<String, Integer> quotas() {
        return split(accounts.all(), accounts.totalThreads());
    }

    /** Tổng số luồng đang chia được (để hàng ảnh biết giữ bao nhiêu ảnh trong hàng). */
    public synchronized int capacity() {
        int n = 0;
        for (int q : quotas().values()) n += q;
        return n;
    }

    public synchronized int used(String accountId, Kind kind) {
        int[] u = inUse.get(accountId);
        return u == null ? 0 : u[kind.ordinal()];
    }

    public boolean configured() {
        return accounts.all().stream().anyMatch(a -> a.key != null && !a.key.isBlank());
    }

    /**
     * Lấy một lượt cho việc MỚI: tài khoản đang chạy được còn trống nhiều nhất; hết chỗ thì chờ (tài khoản thêm / nạp tiền / việc
     * khác xong sẽ đánh thức). Không còn tài khoản nào chạy được → lỗi 402 (dự án tạm dừng như hết tiền).
     */
    public Lease acquire(Kind kind, Consumer<String> say, String what) throws InterruptedException, Api888Exception {
        boolean told = false;
        synchronized (this) {
            while (true) {
                if (!configured()) throw new IllegalStateException("Chưa có tài khoản 888API – vào Tài khoản Seedance › 888API thêm API key");
                Map<String, Integer> q = quotas();
                Api888Accounts.Account best = null;
                double bestFree = 0;
                boolean anyActive = false;
                for (Api888Accounts.Account a : accounts.all()) {
                    if (!active(a)) continue;
                    anyActive = true;
                    int quota = q.getOrDefault(a.id, 0);
                    int free = quota - used(a.id, kind);
                    if (free <= 0) continue;
                    double ratio = (double) free / quota;
                    if (best == null || ratio > bestFree) {
                        best = a;
                        bestFree = ratio;
                    }
                }
                if (best != null) {
                    inUse.computeIfAbsent(best.id, k -> new int[2])[kind.ordinal()]++;
                    return new Lease(best, kind);
                }
                if (!anyActive) {
                    throw new Api888Exception(402, "no_active_account",
                            "Mọi tài khoản 888API đều hết tiền / lỗi key / đang tắt – nạp tiền hoặc thêm tài khoản ở Tài khoản Seedance › 888API", null);
                }
                if (!told && say != null) {
                    say.accept((what == null ? "888API" : what) + " – chờ lượt: mọi tài khoản 888API đang chạy đủ số luồng được chia ("
                            + capacity() + " luồng)…");
                    told = true;
                }
                wait(2000);
            }
        }
    }

    /**
     * Lượt cho việc ĐÃ gửi trên tài khoản {@code accountId} (hỏi tiến độ / tải về bằng đúng key đó) – không chờ, được vượt số luồng.
     * Tài khoản đã bị xoá → dùng tài khoản đầu tiên còn key.
     */
    public synchronized Lease attach(Kind kind, String accountId) {
        Api888Accounts.Account a = accountId == null ? null : accounts.get(accountId);
        if (a == null) a = accounts.all().stream().filter(x -> x.key != null && !x.key.isBlank()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Chưa có tài khoản 888API – vào Tài khoản Seedance › 888API thêm API key"));
        inUse.computeIfAbsent(a.id, k -> new int[2])[kind.ordinal()]++;
        return new Lease(a, kind);
    }

    /** Id các tài khoản có key, tài khoản tên {@code preferName} lên đầu (tải lại task cũ khi chỉ biết tên tài khoản trong log). */
    public List<String> accountIdsPreferring(String preferName) {
        List<String> first = new ArrayList<>();
        List<String> rest = new ArrayList<>();
        for (Api888Accounts.Account a : accounts.all()) {
            if (a.key == null || a.key.isBlank()) continue;
            (preferName != null && preferName.equals(a.name) ? first : rest).add(a.id);
        }
        first.addAll(rest);
        return first;
    }

    /** Client của một tài khoản bất kỳ đang chạy được (xem model, bảng giá…). */
    public Api888Client anyClient() {
        List<Api888Accounts.Account> all = accounts.all();
        for (Api888Accounts.Account a : all) if (active(a)) return new Api888Client(config.api888BaseUrl(), a.key);
        for (Api888Accounts.Account a : all) if (a.key != null && !a.key.isBlank()) return new Api888Client(config.api888BaseUrl(), a.key);
        throw new IllegalStateException("Chưa có tài khoản 888API – vào Tài khoản Seedance › 888API thêm API key");
    }

    // ---------- báo lỗi / tự phân bổ lại ----------

    /**
     * Ghi nhận lỗi của tài khoản lúc GỬI việc. Hết tiền → tài khoản nghỉ (NO_MONEY), key sai → BAD_KEY; các luồng tự chia lại.
     *
     * @return true nếu tài khoản vừa bị cho nghỉ – việc chưa được nhận có thể gửi lại bằng tài khoản khác
     */
    public boolean failed(Lease l, Api888Exception e) {
        Api888Accounts.State st = e.quota() ? Api888Accounts.State.NO_MONEY : e.status() == 401 ? Api888Accounts.State.BAD_KEY : null;
        if (st == null) return false;
        String note = st == Api888Accounts.State.NO_MONEY ? "Hết số dư / hạn mức" : "Key sai hoặc đã bị xoá";
        accounts.setState(l.accountId(), st, note + " – " + e.getMessage());
        log.warn("888API tài khoản {} ({}): {} – chia lại luồng cho tài khoản khác", l.accountId(), l.name(), note);
        synchronized (this) {
            notifyAll();
        }
        return true;
    }

    /** Có tài khoản nào khác (ngoài {@code exceptId}) đang chạy được. */
    public boolean hasOtherActive(String exceptId) {
        return accounts.all().stream().anyMatch(a -> active(a) && !a.id.equals(exceptId));
    }

    /** 888API báo 429 trên tài khoản này: chờ {@code seconds} rồi mới gửi việc mới trên nó. */
    public synchronized void busy(Lease l, long seconds) {
        Instant until = Instant.now().plusSeconds(seconds);
        Instant cur = busyUntil.get(l.accountId());
        if (cur == null || until.isAfter(cur)) busyUntil.put(l.accountId(), until);
    }

    /** Mili-giây còn phải chờ vì 429 trên tài khoản của lượt này (0 = gửi được). */
    public synchronized long busyMillis(Lease l) {
        Instant u = busyUntil.get(l.accountId());
        return u == null ? 0 : Math.max(0, u.toEpochMilli() - System.currentTimeMillis());
    }

    /** Giãn cách gửi trên cùng tài khoản ({@link #SUBMIT_GAP_MS}). */
    public void gap(Lease l) throws InterruptedException {
        long wait;
        synchronized (lastSubmit) {
            long last = lastSubmit.getOrDefault(l.accountId(), 0L);
            long now = System.currentTimeMillis();
            wait = Math.max(0, last + SUBMIT_GAP_MS - now);
            lastSubmit.put(l.accountId(), now + wait);
        }
        if (wait > 0) Thread.sleep(wait);
    }

    /** Thêm / sửa / bật tài khoản, đổi tổng luồng → đánh thức các việc đang chờ lượt. */
    public synchronized void changed() {
        notifyAll();
    }

    // ---------- số dư ----------

    /** Kiểm số dư một tài khoản; hết tiền mà nay có tiền (hoặc key sai nay dùng được) → cho chạy lại. */
    public Map<String, Object> checkBalance(String id) {
        Api888Accounts.Account a = accounts.get(id);
        Map<String, Object> r = new LinkedHashMap<>();
        if (a == null) return r;
        try {
            Map<String, Object> b = new Api888Client(config.api888BaseUrl(), a.key).balance();
            Object d = Json.path(b, "data");
            Object v = Json.path(d, "available_balance") != null ? Json.path(d, "available_balance") : Json.path(d, "wallet_balance");
            Double bal = v instanceof Number n ? n.doubleValue() : v != null ? parse(String.valueOf(v)) : null;
            accounts.setBalance(id, bal, Json.str(d, "currency"));
            if (a.state != Api888Accounts.State.OK && (bal == null || bal > 0)) {
                accounts.setState(id, Api888Accounts.State.OK, null);
                changed();
            }
            r.put("balance", bal);
        } catch (Api888Exception e) {
            if (e.status() == 401) accounts.setState(id, Api888Accounts.State.BAD_KEY, "Key sai hoặc đã bị xoá – " + e.getMessage());
            r.put("error", e.getMessage());
        } catch (Exception e) {
            r.put("error", e.getMessage());
        }
        return r;
    }

    private static Double parse(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    /** Mỗi 5 phút: kiểm lại tài khoản đang nghỉ vì hết tiền (nạp xong là tự chạy lại). */
    @Scheduled(initialDelay = 60_000, fixedDelay = 300_000)
    public void recheckResting() {
        for (Api888Accounts.Account a : accounts.all()) {
            if (a.enabled && a.state == Api888Accounts.State.NO_MONEY) checkBalance(a.id);
        }
    }
}
