package ark;

import java.nio.file.Path;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Backend REST API (/api/v1): Seedream (ảnh), Seedance (video), Virtual Portrait (asset). */
@SpringBootApplication
@EnableScheduling
public class ArkStudioApplication {
    public static void main(String[] args) {
        // Proxy có user:pass (Veo / Flow qua HTTPS): JDK mặc định tắt Basic khi CONNECT → 407. Bật lại (25/12/2026) – phải đặt
        // trước khi dùng HttpClient lần đầu.
        if (System.getProperty("jdk.http.auth.tunneling.disabledSchemes") == null) {
            System.setProperty("jdk.http.auth.tunneling.disabledSchemes", "");
        }
        // H2 (AUTO_SERVER) hỏi tên máy theo IP lúc mở DB: máy bật VPN / Cloudflare WARP phải chờ 8–12 giây mỗi lần mở app. Chỉ định
        // địa chỉ nội bộ thì khỏi hỏi (0,4 giây), và cổng DB chỉ nghe trên máy này (28/12/2026) – phải đặt trước khi mở DB.
        if (System.getProperty("h2.bindAddress") == null) System.setProperty("h2.bindAddress", "127.0.0.1");
        // Bản app desktop (jpackage truyền -Dark.desktop=true): cửa sổ riêng + khay hệ thống, dữ liệu ở %USERPROFILE%\.studio-tool
        if (Boolean.getBoolean("ark.desktop") || java.util.Arrays.asList(args).contains("--desktop")) {
            ark.desktop.DesktopLauncher.launch(args);
            return;
        }
        // H2 database lives in <project>/data whether started from the project root or from backend/
        if (System.getProperty("app.data-dir") == null) {
            System.setProperty("app.data-dir", projectRoot().resolve("data").toString().replace('\\', '/'));
        }
        SpringApplication.run(ArkStudioApplication.class, args);
    }

    public static Path projectRoot() {
        Path cwd = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        return cwd.getFileName() != null && cwd.getFileName().toString().equalsIgnoreCase("backend") ? cwd.getParent() : cwd;
    }
}