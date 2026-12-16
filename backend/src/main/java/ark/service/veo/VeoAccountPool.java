package ark.service.veo;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

import ark.entity.VeoAccount;
import ark.integration.flow.FlowErrors;
import ark.repository.VeoAccountRepository;
import lombok.RequiredArgsConstructor;

/**
 * Chia clip Veo cho các tài khoản (bước 7 kế hoạch 2.0, theo generationQueue.js + accountPool.js của Vidora):
 * mỗi tài khoản tối đa N clip cùng lúc; tài khoản lỗi đăng nhập / hết credit / hết lượt ngày bị loại tạm thời
 * và clip chuyển sang tài khoản còn lại.
 */
@Component
@RequiredArgsConstructor
public class VeoAccountPool {
    private final VeoAccountRepository accounts;
    private final VeoSettings settings;
    private final FlowRpcGate gate;

    /** Tài khoản đang bị loại tạm thời: id → (đến lúc nào, lý do, loại lỗi). */
    public record Bench(Instant until, String reason, FlowErrors.Kind kind) {}

    private final Map<Long, Bench> benched = new ConcurrentHashMap<>();
    /** Đang chạy theo tài khoản: video và ảnh đếm riêng (giới hạn riêng như Vidora). */
    private final Map<Long, AtomicInteger> running = new ConcurrentHashMap<>();
    private final Map<Long, AtomicInteger> runningImages = new ConcurrentHashMap<>();

    public enum Kind { VIDEO, IMAGE }

    /**
     * Tài khoản dùng được cho dự án: tên chọn trong dự án (trống = mọi tài khoản), đang bật, Pro / Ultra (0 credit: chỉ Ultra),
     * không hết phiên. Chưa xét bị loại tạm thời.
     */
    public List<VeoAccount> candidates(String chosen, VeoModels.VeoModel model) {
        List<String> wanted = chosen == null || chosen.isBlank() ? List.of()
                : Arrays.stream(chosen.split(",")).map(String::trim).filter(s -> !s.isEmpty()).map(String::toLowerCase).toList();
        List<VeoAccount> out = new ArrayList<>();
        for (VeoAccount a : accounts.findAllByOrderByNameAsc()) {
            if (a.isDisabled() || a.getStatus() == VeoAccount.Status.EXPIRED) continue;
            if (a.getType() == VeoAccount.Type.FREE) continue;
            if (model.ultraOnly() && a.getType() != VeoAccount.Type.ULTRA) continue;
            if (!wanted.isEmpty() && !wanted.contains(a.getName().toLowerCase())) continue;
            out.add(a);
        }
        return out;
    }

    /** Giữ một chỗ chạy video trên tài khoản rảnh nhất trong danh sách; null nếu tất cả đang đầy / bị loại. */
    public VeoAccount acquire(List<VeoAccount> list) {
        return acquire(list, Kind.VIDEO);
    }

    /**
     * Giữ một chỗ chạy (video hoặc ảnh) trên tài khoản rảnh nhất; null nếu tất cả đang đầy / bị loại.
     * Ưu tiên tài khoản KHÔNG đang nghỉ vì Google chặn tạm "gửi dồn dập" (FlowRpcGate): bị chặn thì lần gửi sau đổi sang
     * tài khoản (cookie) khác gửi ngay, chỉ khi mọi tài khoản đều đang nghỉ mới chờ tài khoản hết nghỉ sớm nhất.
     */
    public synchronized VeoAccount acquire(List<VeoAccount> list, Kind kind) {
        int max = kind == Kind.IMAGE ? settings.imageThreadsPerAccount() : settings.threadsPerAccount();
        // cả app tối đa MAX_TOTAL_THREADS việc mỗi loại, chia cho các tài khoản
        int total = (kind == Kind.IMAGE ? runningImages : running).values().stream().mapToInt(AtomicInteger::get).sum();
        if (total >= VeoSettings.MAX_TOTAL_THREADS) return null;
        VeoAccount best = list.stream().filter(a -> !isBenched(a.getId()))
                .filter(a -> count(a.getId(), kind).get() < max)
                .min(Comparator.<VeoAccount>comparingLong(a -> gate.cooldownLeft(a.getId()))
                        .thenComparingInt(a -> count(a.getId(), kind).get())).orElse(null);
        if (best != null) count(best.getId(), kind).incrementAndGet();
        return best;
    }

    public void release(Long accountId) {
        release(accountId, Kind.VIDEO);
    }

    public void release(Long accountId, Kind kind) {
        count(accountId, kind).updateAndGet(n -> Math.max(0, n - 1));
    }

    /** Số việc (video / ảnh) chạy cùng lúc tối đa trên một tài khoản. */
    public int perAccount(Kind kind) {
        return kind == Kind.IMAGE ? settings.imageThreadsPerAccount() : settings.threadsPerAccount();
    }

    /** Số luồng tối đa thực tế cho danh sách tài khoản: mỗi tài khoản × số tài khoản còn dùng được, không quá trần cả app. */
    public int capacity(List<VeoAccount> list, Kind kind) {
        int per = kind == Kind.IMAGE ? settings.imageThreadsPerAccount() : settings.threadsPerAccount();
        return Math.min(VeoSettings.MAX_TOTAL_THREADS, per * (int) list.stream().filter(a -> !isBenched(a.getId())).count());
    }

    /** Có tài khoản nào khác {@code except} chưa bị loại và không đang nghỉ vì bị chặn tạm (đổi sang gửi ngay được). */
    public boolean anyFresh(List<VeoAccount> list, Long except) {
        return list.stream().anyMatch(a -> !a.getId().equals(except) && !isBenched(a.getId()) && gate.cooldownLeft(a.getId()) == 0);
    }

    /** Còn tài khoản nào trong danh sách chưa bị loại không. */
    public boolean anyUsable(List<VeoAccount> list) {
        return list.stream().anyMatch(a -> !isBenched(a.getId()));
    }

    /** Loại tạm thời theo loại lỗi: hết lượt ngày → tới 0h hôm sau; hết phiên / credit / 403 / bị Google nghi ngờ → 30 phút. */
    public void bench(Long accountId, FlowErrors.Kind kind, String why) {
        Instant until = kind == FlowErrors.Kind.DAILY_QUOTA
                ? LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
                : Instant.now().plusSeconds(30 * 60);
        benched.put(accountId, new Bench(until, why, kind));
    }

    /** Các tài khoản đang bị loại (còn hạn loại). */
    public Map<Long, Bench> benchedNow() {
        Map<Long, Bench> m = new LinkedHashMap<>();
        for (Long id : List.copyOf(benched.keySet())) if (isBenched(id)) {
            Bench b = benched.get(id);
            if (b != null) m.put(id, b);
        }
        return m;
    }

    /** Bỏ loại (vd: tài khoản đã có credit lại). */
    public void unbench(Long accountId) {
        if (benched.remove(accountId) != null) gate.reset(accountId);
    }

    /** "Dùng lại ngay" một tài khoản bị loại. */
    public void release(Long accountId, boolean unbench) {
        if (unbench) unbench(accountId);
    }

    public boolean isBenched(Long id) {
        Bench b = benched.get(id);
        if (b == null) return false;
        if (Instant.now().isAfter(b.until())) {
            benched.remove(id);
            return false;
        }
        return true;
    }

    /** Trạng thái cho giao diện: id → {running, benchedUntil, reason}. */
    public Map<Long, Map<String, Object>> snapshot() {
        Map<Long, Map<String, Object>> out = new LinkedHashMap<>();
        for (VeoAccount a : accounts.findAllByOrderByNameAsc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("running", count(a.getId()).get());
            m.put("runningImages", count(a.getId(), Kind.IMAGE).get());
            if (isBenched(a.getId())) {
                Bench b = benched.get(a.getId());
                if (b != null) {
                    m.put("benchedUntil", b.until().toString());
                    m.put("benchReason", b.reason());
                }
            }
            out.put(a.getId(), m);
        }
        return out;
    }

    private AtomicInteger count(Long id) {
        return running.computeIfAbsent(id, k -> new AtomicInteger());
    }

    private AtomicInteger count(Long id, Kind kind) {
        return (kind == Kind.IMAGE ? runningImages : running).computeIfAbsent(id, k -> new AtomicInteger());
    }
}
