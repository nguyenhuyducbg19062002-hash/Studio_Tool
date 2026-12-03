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

    /** Tài khoản đang bị loại tạm thời: id → (đến lúc nào, lý do). */
    public record Bench(Instant until, String reason) {}

    private final Map<Long, Bench> benched = new ConcurrentHashMap<>();
    private final Map<Long, AtomicInteger> running = new ConcurrentHashMap<>();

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

    /** Giữ một chỗ chạy trên tài khoản rảnh nhất trong danh sách; null nếu tất cả đang đầy / bị loại. */
    public synchronized VeoAccount acquire(List<VeoAccount> list) {
        int max = settings.threadsPerAccount();
        VeoAccount best = list.stream().filter(a -> !isBenched(a.getId()))
                .filter(a -> count(a.getId()).get() < max)
                .min(Comparator.comparingInt(a -> count(a.getId()).get())).orElse(null);
        if (best != null) count(best.getId()).incrementAndGet();
        return best;
    }

    public void release(Long accountId) {
        count(accountId).updateAndGet(n -> Math.max(0, n - 1));
    }

    /** Còn tài khoản nào trong danh sách chưa bị loại không. */
    public boolean anyUsable(List<VeoAccount> list) {
        return list.stream().anyMatch(a -> !isBenched(a.getId()));
    }

    /** Loại tạm thời theo loại lỗi: hết lượt ngày → tới 0h hôm sau; hết phiên / credit / 403 → 30 phút. */
    public void bench(Long accountId, FlowErrors.Kind kind, String why) {
        Instant until = kind == FlowErrors.Kind.DAILY_QUOTA
                ? LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
                : Instant.now().plusSeconds(30 * 60);
        benched.put(accountId, new Bench(until, why));
    }

    /** "Dùng lại ngay" một tài khoản bị loại. */
    public void release(Long accountId, boolean unbench) {
        if (unbench) benched.remove(accountId);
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
}
