package ark.service.access;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import ark.desktop.DesktopLauncher;
import lombok.extern.slf4j.Slf4j;

/** Lý do app tự tắt lần trước, để lần mở sau nói cho người dùng đúng một lần. */
@Slf4j
public final class LastClose {
    private LastClose() {}

    private static Path file() {
        return DesktopLauncher.home().resolve("last-close.txt");
    }

    static void save(String reason) {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), reason);
        } catch (IOException e) {
            log.warn("Không ghi được lý do tắt app: {}", e.toString());
        }
    }

    /** Đọc rồi xóa; null = lần trước tắt bình thường. */
    public static String take() {
        try {
            if (!Files.exists(file())) return null;
            String s = Files.readString(file());
            Files.delete(file());
            return s;
        } catch (IOException e) {
            return null;
        }
    }
}
