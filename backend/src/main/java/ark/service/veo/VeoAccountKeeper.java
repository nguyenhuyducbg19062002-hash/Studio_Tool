package ark.service.veo;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import ark.dto.VeoAccountDto;
import ark.entity.VeoAccount;
import ark.repository.VeoAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Giữ cookie + credit của tài khoản Google Flow luôn mới, không cần bấm tay:
 * <ul>
 * <li>Cứ {@link VeoSettings#autoRefreshMinutes()} phút kiểm tra mỗi tài khoản đang bật: mở phiên Flow (Google trả cookie
 * mới thì ghi đè cookie cũ), đọc credit.</li>
 * <li>Cookie hết hạn / chưa có cookie mà có email + mật khẩu → tự đăng nhập lại ngầm (Chrome ngoài màn hình) để lấy
 * cookie mới nhất rồi load credit. Mỗi tài khoản thử tự đăng nhập tối đa 1 lần / 20 phút.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VeoAccountKeeper {
    private static final Duration RETRY_LOGIN = Duration.ofMinutes(20);

    private final VeoAccountRepository accounts;
    private final VeoCookieStore cookies;
    private final VeoSettings settings;
    private final FlowSessionService sessions;
    private final VeoLoginService login;

    @org.springframework.beans.factory.annotation.Value("${app.veo-keeper:true}")
    private boolean enabled;

    private final Map<Long, Instant> lastAutoLogin = new ConcurrentHashMap<>();
    private final Set<Long> soon = ConcurrentHashMap.newKeySet();

    /** Kiểm tra tài khoản này ở lượt tới (vài giây), không chờ hết chu kỳ. */
    public void refreshSoon(Long id) {
        soon.add(id);
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 12000)
    public void tick() {
        if (!enabled) return;
        int minutes = settings.autoRefreshMinutes();
        for (VeoAccount a : accounts.findAll()) {
            Long id = a.getId();
            boolean asked = soon.remove(id);
            if (a.isDisabled() || login.busy(id)) continue;
            if (minutes <= 0 && !asked) continue;
            try {
                keep(a, minutes, asked);
            } catch (Exception e) {
                log.warn("Tự làm mới tài khoản Veo {}: {}", a.getName(), e.getMessage());
            }
        }
    }

    private void keep(VeoAccount a, int minutes, boolean asked) {
        Long id = a.getId();
        boolean canLogin = a.getEmail() != null && !a.getEmail().isBlank() && cookies.login(id).containsKey("password");
        if (!cookies.has(id)) {
            if (canLogin) tryLogin(id, a.getName(), "chưa có cookie");
            return;
        }
        if (a.getStatus() == VeoAccount.Status.EXPIRED) {
            tryLogin(id, a.getName(), "cookie hết hạn");
            return;
        }
        boolean due = a.getLastCheckedAt() == null || minutes > 0 && a.getLastCheckedAt().isBefore(Instant.now().minus(Duration.ofMinutes(minutes)));
        if (!due && !asked) return;
        VeoAccountDto d = sessions.check(id); // làm mới cookie (Set-Cookie) + credit
        if (d.status() == VeoAccount.Status.EXPIRED) tryLogin(id, a.getName(), "cookie hết hạn");
    }

    private void tryLogin(Long id, String name, String why) {
        Instant last = lastAutoLogin.get(id);
        if (last != null && last.isAfter(Instant.now().minus(RETRY_LOGIN))) return;
        if (login.autoLogin(id)) {
            lastAutoLogin.put(id, Instant.now());
            log.info("Tài khoản Veo {}: {} → tự lấy cookie mới", name, why);
        }
    }
}
