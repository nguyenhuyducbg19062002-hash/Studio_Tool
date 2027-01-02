package ark.service;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import ark.config.Config;
import ark.service.muse.MuseProfiles;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Hàng chờ tài khoản Muse (26/12/2026). Người dùng nhập 100 tài khoản nhưng chỉ cần 10–20 hồ sơ Chrome chạy cùng lúc:
 * <ul>
 * <li>Giữ tối đa {@link Config#museActiveLimit()} tài khoản "đang dùng" (đã đăng nhập, còn lượt). Thiếu thì tự đăng nhập tài
 * khoản kế tiếp trong hàng chờ (thêm sớm nhất trước), mỗi lượt {@link Config#museRotateParallel()} tài khoản.</li>
 * <li>Tài khoản hết lượt tuần, hoặc lỗi đăng nhập {@link MuseAccounts#MAX_FAILS} lần → đóng Chrome, xoá hồ sơ (đỡ tốn ổ đĩa;
 * Urban VPN đã lưu sẵn ở muse-vpn-template). Hết thời gian nghỉ thì tài khoản hết lượt tự quay lại hàng chờ.</li>
 * </ul>
 * Chỉ áp cho tài khoản app tự đăng nhập được (cookie / email + hộp thư); tài khoản đăng nhập tay giữ nguyên hồ sơ.
 */
@Slf4j
@Component
public class MuseRotation {
    private final MuseService muse;
    private final MuseAccounts accounts;
    private final Config config;
    private final ark.service.access.WorkGate gate;
    private final ExecutorService pool = Executors.newFixedThreadPool(10, r -> {
        Thread t = new Thread(r, "muse-hang-cho");
        t.setDaemon(true);
        return t;
    });

    public MuseRotation(MuseService muse, MuseAccounts accounts, Config config, ark.service.access.WorkGate gate) {
        this.gate = gate;
        this.muse = muse;
        this.accounts = accounts;
        this.config = config;
    }

    @PreDestroy
    void stop() {
        pool.shutdownNow();
    }

    @Scheduled(initialDelay = 20_000, fixedDelay = 15_000)
    public void tick() {
        if (!config.museRotate() || !gate.running()) return;
        try {
            retireSpent();
            java.util.Set<String> act = muse.computeActiveSet();
            muse.activeSet = act;
            park(act);
            fill(act.size());
        } catch (Exception e) {
            log.warn("Hàng chờ Muse: {}", e.toString());
        }
    }

    /** Hết lượt / lỗi hẳn mà hồ sơ Chrome còn trên đĩa, không clip nào đang chạy → xoá hồ sơ. */
    void retireSpent() {
        for (MuseAccounts.Account a : accounts.all()) {
            if (!MuseAccounts.canRotate(a) || muse.working(a.id)) continue;
            boolean spent = MuseAccounts.exhausted(a);
            if (!spent && !a.failed) continue;
            if (!Files.exists(MuseProfiles.dir(a.id)) || muse.busy(a.id)) continue;
            String label = a.email != null ? a.email : a.name;
            muse.closeBrowser(a.id);
            MuseProfiles.keepVpn(a.id); // giữ Urban VPN làm mẫu trước khi xoá
            boolean gone = MuseProfiles.delete(a.id);
            accounts.retired(a.id, spent ? (a.note != null ? a.note : "Hết lượt") + " – đã xoá hồ sơ Chrome"
                    : (a.note != null ? a.note : "Lỗi") + " – đã xoá hồ sơ Chrome, bấm Tự làm để thử lại");
            log.info("Hàng chờ Muse: {} {} → {}", label, spent ? "hết lượt" : "lỗi", gone ? "đã xoá hồ sơ" : "hồ sơ còn file bị khoá");
        }
    }

    /**
     * Giữ RAM: tài khoản trong nhóm đang dùng mà rảnh {@link MuseService#IDLE_CLOSE_MS} → đóng Chrome. Tài khoản đã đăng nhập
     * ngoài nhóm đang dùng → đóng Chrome (giữ hồ sơ để tới lượt khỏi đăng nhập lại). Tài khoản
     * chờ chưa đăng nhập mà có hồ sơ (tạo từ trước) → xoá hồ sơ, tới lượt hàng chờ tạo lại.
     */
    void park(java.util.Set<String> act) {
        long now = System.currentTimeMillis();
        for (MuseAccounts.Account a : accounts.all()) {
            if (muse.busy(a.id) || muse.working(a.id)) continue;
            String label = a.email != null ? a.email : a.name;
            if (act.contains(a.id)) {
                // không chạy video → đóng Chrome (đỡ RAM); có clip thì app tự mở lại, tự bật lại VPN nếu cần
                if (muse.chromeOpen(a.id)) {
                    long last = muse.lastUsed.computeIfAbsent(a.id, k -> now);
                    if (now - last >= MuseService.IDLE_CLOSE_MS) {
                        muse.closeBrowser(a.id);
                        muse.lastUsed.remove(a.id);
                        log.info("Hàng chờ Muse: {} rảnh {} phút – đóng Chrome, chạy video thì mở lại", label, (now - last) / 60_000);
                    }
                }
                continue;
            }
            if (MuseAccounts.active(a)) {
                if (muse.chromeOpen(a.id)) {
                    muse.closeBrowser(a.id);
                    log.info("Hàng chờ Muse: {} ngoài nhóm đang dùng – đóng Chrome cho đỡ RAM", label);
                }
            } else if (MuseAccounts.waiting(a) && Files.exists(MuseProfiles.dir(a.id))) {
                muse.closeBrowser(a.id);
                MuseProfiles.keepVpn(a.id);
                if (MuseProfiles.delete(a.id)) log.info("Hàng chờ Muse: {} đang chờ – xoá hồ sơ tạo trước, tới lượt sẽ tạo lại", label);
            }
        }
    }

    /** Còn chỗ thì đăng nhập tài khoản kế tiếp trong hàng chờ. */
    void fill(int active) {
        List<MuseAccounts.Account> all = accounts.all();
        int slots = config.museActiveLimit() - active - muse.rotating.size();
        int free = config.museRotateParallel() - muse.rotating.size();
        int n = Math.min(slots, free);
        if (n <= 0) return;
        List<MuseAccounts.Account> wait = new ArrayList<>();
        for (MuseAccounts.Account a : all) if (MuseAccounts.waiting(a) && !muse.working(a.id) && !muse.busy(a.id)) wait.add(a);
        wait.sort(Comparator.comparingLong((MuseAccounts.Account a) -> a.createdAt > 0 ? a.createdAt : Long.MAX_VALUE)
                .thenComparing(a -> a.id));
        for (int i = 0; i < Math.min(n, wait.size()); i++) {
            String id = wait.get(i).id;
            if (!muse.rotating.add(id)) continue;
            pool.submit(() -> login(id));
        }
    }

    private void login(String id) {
        try {
            MuseAccounts.Account a = accounts.get(id);
            if (a == null) return;
            String label = a.email != null ? a.email : a.name;
            log.info("Hàng chờ Muse: đăng nhập {}", label);
            Map<String, Object> r;
            try {
                r = muse.setup(id);
            } catch (Exception e) {
                r = new LinkedHashMap<>();
                r.put("steps", List.of("Lỗi: " + ark.exception.GlobalExceptionHandler.describe(e)));
            }
            MuseAccounts.Account now = accounts.get(id);
            if (now != null && !now.cookieApplied) {
                accounts.markFailed(id, "Hàng chờ: đăng nhập chưa được – " + r.getOrDefault("steps", ""));
                log.info("Hàng chờ Muse: {} chưa đăng nhập được (lần {}): {}", label, now.failCount + 1, r.get("steps"));
            }
        } finally {
            muse.rotating.remove(id);
        }
    }
}
