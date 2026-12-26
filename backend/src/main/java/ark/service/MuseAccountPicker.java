package ark.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import ark.config.Config;
import ark.integration.byteplus.Json;
import ark.service.muse.MuseProfiles;
import ark.service.veo.ChromeCdp;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Chọn tài khoản Muse cho clip (giới hạn video / tuần, đang bận), ghi IP và kiểm nước của IP ra.
 * Tách từ MuseService.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class MuseAccountPicker {
    private final MuseService sr;

    MuseAccountPicker(MuseService sr) {
        this.sr = sr;
    }

    /**
     * Chọn tài khoản còn lượt và còn chỗ chạy, giữ chỗ (inFlight+1). Chờ khi các tài khoản còn lượt đều đang bận;
     * ném {@link Exhausted} khi không tài khoản nào còn lượt.
     */
    String acquire(java.util.Set<String> skip, Consumer<String> say, BooleanSupplier cancelled) throws Exception {
        int limit = sr.config.museVideoLimit();
        int per = sr.config.museMaxParallel();
        while (true) {
            String best = null;
            int bestLeft = -1;
            boolean anyLeft = false;
            boolean standby = false;
            synchronized (sr.inFlight) {
                for (MuseAccounts.Account a : sr.accounts.all()) {
                    if (!a.enabled || MuseAccounts.exhausted(a) || skip.contains(a.id)) continue;
                    // tài khoản nhập hàng loạt (cookie / email+OTP) mà chưa đăng nhập xong thì chưa chia clip
                    boolean hasCreds = (a.cookie != null && !a.cookie.isBlank()) || (a.email != null && a.otpUrl != null && !a.otpUrl.isBlank());
                    if (hasCreds && !a.cookieApplied) continue;
                    if (!sr.usable(a.id)) { // hàng chờ: ngoài nhóm đang dùng → chờ tới lượt (không mở thêm Chrome)
                        standby = true;
                        continue;
                    }
                    int busy = sr.inFlight.getOrDefault(a.id, 0);
                    int left = (limit > 0 ? limit - a.used : 1000) - busy; // giữ chỗ cho clip đang chạy
                    if (left <= 0) continue;
                    anyLeft = true;
                    if (busy >= per) continue;
                    if (left > bestLeft) {
                        best = a.id;
                        bestLeft = left;
                    }
                }
                if (best != null) {
                    sr.inFlight.merge(best, 1, Integer::sum);
                    sr.lastUsed.put(best, System.currentTimeMillis());
                    return best;
                }
            }
            if (!anyLeft) {
                boolean someBusy;
                synchronized (sr.inFlight) {
                    someBusy = sr.inFlight.values().stream().anyMatch(n -> n > 0);
                }
                if (!someBusy && !standby && !sr.rotationPending()) throw new MuseService.Exhausted(exhaustedMessage(limit));
            }
            say.accept(anyLeft ? "Chờ tài khoản Muse rảnh (mỗi tài khoản tối đa " + per + " clip cùng lúc)…"
                    : standby || sr.rotationPending() ? "Chờ hàng chờ đăng nhập tài khoản Muse kế tiếp…" : "Các tài khoản Muse còn lượt đang bận, chờ…");
            MusePage.sleepUnlessCancelled(5000, cancelled);
        }
    }
    void release(String acct) {
        sr.lastUsed.put(acct, System.currentTimeMillis());
        synchronized (sr.inFlight) {
            sr.inFlight.merge(acct, -1, Integer::sum);
            if (sr.inFlight.get(acct) <= 0) sr.inFlight.remove(acct);
        }
    }
    String exhaustedMessage(int limit) {
        StringBuilder b = new StringBuilder("Hết lượt Muse ở mọi tài khoản");
        long soonest = Long.MAX_VALUE;
        int on = 0;
        for (MuseAccounts.Account a : sr.accounts.all()) {
            if (!a.enabled) continue;
            on++;
            if (MuseAccounts.exhausted(a)) soonest = Math.min(soonest, a.exhaustedUntil);
        }
        b.append(" (").append(on).append(" tài khoản, mỗi tài khoản ").append(limit).append(" video)");
        if (soonest != Long.MAX_VALUE) {
            b.append(" – sớm nhất có lượt lại lúc ").append(java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM")
                    .format(java.time.Instant.ofEpochMilli(soonest).atZone(java.time.ZoneId.systemDefault())));
        }
        return b.append(". Thêm tài khoản ở Cài đặt › Muse (hoặc bấm \"Đặt lại\" nếu Muse đã cho lượt mới) rồi bấm Chạy").toString();
    }
    /** Ghi IP hiện tại của hồ sơ (sau khi bấm "Bật US") để bảng tài khoản hiện IP và báo trùng. */
    void noteIp(String acct, ChromeCdp.Session s) {
        MuseAccounts.Account a = sr.accounts.get(acct);
        exitCountry(acct, s, null, a != null && a.name != null ? a.name : acct);
    }
    /** Quốc gia của IP mà Chrome Muse đang đi ra (qua extension VPN); null nếu không đọc được. Ghi luôn IP vào tài khoản. */
    String exitCountry(String acct, ChromeCdp.Session s, Consumer<String> say, String label) {
        try {
            Object c = s.evalStrict("fetch('https://ipinfo.io/json', {cache: 'no-store'}).then(r => r.json())"
                    + ".then(j => (j.country || '') + '|' + (j.ip || '') + '|' + (j.city || '')).catch(() => null)", 20);
            if (!(c instanceof String str) || str.isBlank()) return null;
            String[] p = str.split("\\|", -1);
            String country = p[0].isBlank() ? null : p[0];
            String ip = p.length > 1 && !p[1].isBlank() ? p[1] : null;
            if (ip != null && country != null) {
                String where = p.length > 2 && !p[2].isBlank() ? country + " · " + p[2] : country;
                List<String> same = sr.accounts.setIp(acct, ip, where);
                if (!same.isEmpty() && say != null) {
                    say.accept("⚠ " + label + " đang ra cùng IP " + ip + " với " + String.join(", ", same)
                            + " – Urban VPN cấp trùng máy chủ; nên bấm nối lại VPN ở một hồ sơ để đổi IP");
                }
                log.info("Muse {}: IP {} ({}){}", label, ip, where, same.isEmpty() ? "" : " – TRÙNG với " + same);
            }
            return country;
        } catch (Exception e) {
            return null;
        }
    }
    /** Trước khi gửi: Chrome Muse phải ra IP đúng nước (mặc định US). Sai nước thì tự bật Urban VPN; không được thì chờ người dùng. */
    void requireCountry(String acct, ChromeCdp.Session s, String label, Consumer<String> say, BooleanSupplier cancelled) throws Exception {
        String want = sr.config.museCountry();
        if (want.isEmpty()) return;
        boolean tried = false;
        long end = System.currentTimeMillis() + 5 * 60_000L;
        while (true) {
            String c = exitCountry(acct, s, say, label);
            if (c == null || want.equalsIgnoreCase(c)) return; // không đọc được IP thì cứ gửi (Muse sẽ tự báo nếu bị chặn)
            if (!tried && sr.hasVpnExtension(acct) && !sr.hasProxy(acct)) { // tự bật VPN một lần (tài khoản dùng proxy riêng thì không)
                tried = true;
                say.accept("Đang tự bật Urban VPN (US) cho " + label + "…");
                try {
                    if (sr.connectVpn(acct)) continue;
                } catch (Exception e) {
                    log.debug("connectVpn {}: {}", acct, e.toString());
                }
            }
            if (System.currentTimeMillis() > end) {
                throw new IOException("Chrome của " + label + " đang ra IP " + c + " (cần " + want + ") – bật Urban VPN chọn United States rồi chạy lại");
            }
            say.accept("⚠ Chrome của " + label + " đang ra IP " + c + ", cần " + want + " – bật Urban VPN (United States); app chờ…");
            MusePage.sleepUnlessCancelled(15_000, cancelled);
        }
    }
}
