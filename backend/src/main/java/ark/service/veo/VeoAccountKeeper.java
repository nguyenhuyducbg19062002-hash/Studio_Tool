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
    private final VeoAccountPool pool;
    private final ark.repository.ScriptProjectRepository projects;
    private final org.springframework.beans.factory.ObjectProvider<ark.service.ScriptRunner> runner;
    private final ark.service.access.WorkGate gate;

    /** Tài khoản bị loại (hết credit / quota…): cứ chừng này kiểm tra lại credit một lần. */
    static final Duration RECHECK_BENCHED = Duration.ofMinutes(1);
    private final Map<Long, Instant> lastBenchCheck = new ConcurrentHashMap<>();
    /** Credit lúc tài khoản bị loại vì hết credit / quota (theo từng lần loại) – chỉ bỏ loại khi credit tăng lên. */
    private final Map<VeoAccountPool.Bench, Integer> creditsAtBench = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Value("${app.veo-keeper:true}")
    private boolean enabled;

    private final Map<Long, Instant> lastAutoLogin = new ConcurrentHashMap<>();
    private final Set<Long> soon = ConcurrentHashMap.newKeySet();

    /** Kiểm tra tài khoản này ở lượt tới (vài giây), không chờ hết chu kỳ. */
    public void refreshSoon(Long id) {
        soon.add(id);
    }

    /**
     * Kiểm tra tài khoản gọi mạng Google (mỗi bước chờ tới cả phút) – chạy ở luồng riêng (25/12/2026). Trước đây chạy ngay trên
     * luồng hẹn giờ duy nhất của app nên lúc Google chậm / proxy chết thì việc chia clip, chia ảnh của mọi dự án đứng theo.
     */
    private final java.util.concurrent.ExecutorService worker = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "veo-keeper");
        t.setDaemon(true);
        return t;
    });
    private final java.util.concurrent.atomic.AtomicBoolean ticking = new java.util.concurrent.atomic.AtomicBoolean();

    @Scheduled(fixedDelay = 5000, initialDelay = 12000)
    public void tick() {
        if (!enabled || !gate.running() || !ticking.compareAndSet(false, true)) return; // lượt trước chưa xong thì bỏ lượt này
        try {
            worker.submit(() -> {
                try {
                    runTick();
                } finally {
                    ticking.set(false);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            ticking.set(false);
        }
    }

    @jakarta.annotation.PreDestroy
    void stopWorker() {
        worker.shutdown(); // không ngắt luồng: ngắt lúc đang ghi có thể làm hỏng file H2
    }

    void runTick() {
        if (!enabled) return;
        recheckBenched();
        if (gate.acceptsNew()) resumeWaitingProjects();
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

    /**
     * Tài khoản bị loại vì hết credit / hết quota / hết phiên: mỗi phút kiểm tra lại; có credit lại (và đăng nhập OK) thì
     * bỏ loại để dùng tiếp ngay, không chờ hết hạn loại.
     */
    void recheckBenched() {
        for (Map.Entry<Long, VeoAccountPool.Bench> e : pool.benchedNow().entrySet()) {
            Long id = e.getKey();
            // bị Google nghi ngờ (UNUSUAL_ACTIVITY lặp lại): trang Flow vẫn mở được nên kiểm tra credit luôn "OK" → không tự bỏ loại,
            // chờ hết 30 phút hoặc người dùng bấm Dùng lại ngay
            if (e.getValue().kind() == ark.integration.flow.FlowErrors.Kind.SUSPECTED) continue;
            Instant last = lastBenchCheck.get(id);
            if (last != null && last.isAfter(Instant.now().minus(RECHECK_BENCHED))) continue;
            VeoAccount a = accounts.findById(id).orElse(null);
            if (a == null || a.isDisabled() || login.busy(id) || !cookies.has(id)) continue;
            lastBenchCheck.put(id, Instant.now());
            Integer known = a.getCredits(); // credit đã biết trước lần kiểm tra này (gần lúc bị loại nhất)
            try {
                VeoAccountDto d = sessions.check(id);
                if (d.status() == VeoAccount.Status.ACTIVE && d.lastError() == null && creditsBack(e.getValue(), known, d.credits())) {
                    pool.unbench(id);
                    creditsAtBench.remove(e.getValue());
                    log.info("Tài khoản Veo {} đã có credit lại ({}) – dùng tiếp", a.getName(), d.credits());
                }
            } catch (Exception ex) {
                log.warn("Kiểm tra lại tài khoản Veo {}: {}", a.getName(), ex.getMessage());
            }
        }
    }

    /**
     * Có dùng lại được chưa. Bị loại vì hết credit / hết quota: còn ít credit (vd 2, video cần 5) thì "> 0" vẫn đúng → trước đây
     * cứ mỗi phút bỏ loại, gửi lại, bị từ chối lại (16/12/2026: dự án lặp lỗi "Hết tài khoản" liên tục). Giờ chỉ dùng lại khi credit
     * tăng so với lúc bị loại (nạp thêm / Google đặt lại); không thì chờ hết hạn loại.
     */
    boolean creditsBack(VeoAccountPool.Bench b, Integer known, Integer credits) {
        if (credits == null) return true;
        if (credits <= 0) return false;
        if (b.kind() != ark.integration.flow.FlowErrors.Kind.CREDIT && b.kind() != ark.integration.flow.FlowErrors.Kind.DAILY_QUOTA) return true;
        if (known == null) return true; // chưa biết credit trước đó → không so được, dùng lại như cũ
        creditsAtBench.keySet().removeIf(k -> k.until().isBefore(Instant.now()));
        Integer before = creditsAtBench.putIfAbsent(b, known);
        return credits > (before != null ? before : known);
    }

    /** Dự án tạm dừng vì hết tài khoản: có tài khoản dùng được (có credit) trở lại thì tự chạy tiếp. */
    void resumeWaitingProjects() {
        for (ark.entity.ScriptProject p : projects.findByStatus(ark.entity.ScriptProject.Status.PAUSED)) {
            if (!ark.service.ScriptRunner.waitingForAccount(p)) continue;
            var list = pool.candidates(p.getVeoAccounts(), VeoModels.model(p.getVeoModel()));
            boolean ready = list.stream().anyMatch(a -> !pool.isBenched(a.getId()) && (a.getCredits() == null || a.getCredits() > 0));
            if (ready) {
                runner.getObject().resumeWaitingProject(p.getId());
                log.info("Dự án {}: có tài khoản Google dùng được lại – tự chạy tiếp", p.getName());
            }
        }
    }
}
