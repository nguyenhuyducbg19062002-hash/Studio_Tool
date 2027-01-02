package ark.testing;

import java.nio.file.Path;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Tự áp cho mọi lớp test (META-INF/services + junit-platform.properties), kể cả khi chạy từ IDE không qua cấu hình surefire: thư mục
 * người dùng của test luôn là target/test-data/home, không bao giờ là .studio-tool thật, phiên đăng nhập App Manager cũng vậy. Test cũng không tự tải công cụ 4K (~2 GB).
 */
public class KeepOffRealData implements BeforeAllCallback {
    static {
        String real = System.getenv("USERPROFILE") != null ? System.getenv("USERPROFILE") : System.getenv("HOME");
        if (real != null && Path.of(System.getProperty("user.home")).toAbsolutePath().normalize().equals(Path.of(real).toAbsolutePath().normalize())) {
            System.setProperty("user.home", Path.of("target", "test-data", "home").toAbsolutePath().toString());
        }
        System.setProperty("app-manager.dir", Path.of("target", "test-data", "app-manager").toAbsolutePath().toString());
        System.setProperty("ark.upscale.auto-install", "false");
    }

    @Override
    public void beforeAll(ExtensionContext context) {
        // chỉ cần được nạp
    }
}
