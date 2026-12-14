package ark.service.veo;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Tắt app thì tắt mọi Chrome do app mở (Chrome captcha, Chrome đăng nhập, Chrome "Mở Chrome" của tài khoản) – nhận ra
 * bằng thư mục hồ sơ nằm trong thư mục Veo của app, Chrome riêng của người dùng không bị đụng tới.
 * <ul>
 * <li>Lúc thoát: đóng hết, sau khi các dịch vụ đã tự đóng Chrome của mình – FlowCaptchaService / VeoLoginService có
 * {@code @DependsOn("appChromeCleaner")} nên Spring huỷ chúng TRƯỚC bean này (@Order không quyết định thứ tự huỷ).</li>
 * <li>Lúc mở app: dọn Chrome sót lại khi lần trước app bị tắt ngang (crash / tắt tiến trình) – ở ApplicationStartedEvent, luôn
 * chạy trước mọi listener ApplicationReadyEvent (ScriptRunner.recover… có thể mở Chrome captcha ngay).</li>
 * </ul>
 */
@Slf4j
@Component
public class AppChromeCleaner {
    private final Path veoDir;

    /** Chỉ bản desktop (-Dark.desktop=true): test / chạy dev không đóng nhầm Chrome của app đang mở. */
    @Value("${ark.desktop:false}")
    private boolean enabled;

    public AppChromeCleaner(@Value("${app.veo-dir:#{systemProperties['user.home']}/.studio-tool/veo}") String veoDir) {
        this.veoDir = Path.of(veoDir);
    }

    @EventListener(ApplicationStartedEvent.class)
    public void cleanLeftovers() {
        if (!enabled) return;
        int n = ChromeLauncher.killStale(veoDir);
        if (n > 0) log.info("Đã đóng {} Chrome sót lại từ lần chạy trước", n);
    }

    @PreDestroy
    void closeAll() {
        if (!enabled) return;
        int n = ChromeLauncher.killStale(veoDir);
        if (n > 0) log.info("Tắt app: đã đóng {} tiến trình Chrome của app", n);
    }
}
