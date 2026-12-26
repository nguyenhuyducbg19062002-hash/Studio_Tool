package ark.service.veo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cookie Google của từng tài khoản Veo: một file &lt;id&gt;.txt trong %USERPROFILE%\.studio-tool\veo\cookies
 * (đổi được bằng app.veo-dir). Không lưu vào DB, không trả qua API, không ghi log.
 */
@Component
public class VeoCookieStore {
    private final Path dir;

    public VeoCookieStore(@Value("${app.veo-dir:#{systemProperties['user.home']}/.studio-tool/veo}") String veoDir) {
        this.dir = Path.of(veoDir).resolve("cookies");
    }

    public Path dir() {
        return dir;
    }

    private Path file(Long accountId) {
        return dir.resolve(accountId + ".txt");
    }

    public boolean has(Long accountId) {
        return Files.isRegularFile(file(accountId));
    }

    /** Lần cuối cookie được ghi (đăng nhập / Google trả cookie mới); null nếu chưa có. */
    public java.time.Instant updatedAt(Long accountId) {
        try {
            return has(accountId) ? Files.getLastModifiedTime(file(accountId)).toInstant() : null;
        } catch (IOException e) {
            return null;
        }
    }

    public String get(Long accountId) {
        try {
            return has(accountId) ? Files.readString(file(accountId), StandardCharsets.UTF_8).trim() : null;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Ghi cookie (nhiều luồng cùng lúc: mỗi lần một file tạm riêng, ghi tuần tự; Windows đang khoá file đích – diệt virus /
     * luồng khác đang đọc – thì thử lại vài lần).
     */
    public synchronized void put(Long accountId, String cookie) throws IOException {
        Files.createDirectories(dir);
        String value = normalize(cookie);
        if (value.equals(get(accountId))) return; // không đổi thì thôi
        Path tmp = dir.resolve(accountId + "." + java.util.UUID.randomUUID().toString().substring(0, 8) + ".tmp");
        try (java.nio.channels.FileChannel ch = java.nio.channels.FileChannel.open(tmp, java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.WRITE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
            ch.write(java.nio.ByteBuffer.wrap(value.getBytes(StandardCharsets.UTF_8)));
            ch.force(true); // ép xuống ổ trước khi đổi tên (máy tắt ngang không ra file toàn byte 0)
        }
        try {
            for (int i = 0; ; i++) {
                try {
                    Files.move(tmp, file(accountId), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    return;
                } catch (IOException e) {
                    if (i >= 9) {
                        Files.writeString(file(accountId), value, StandardCharsets.UTF_8); // cách cuối: ghi đè trực tiếp
                        return;
                    }
                    try {
                        Thread.sleep(100L * (i + 1));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw e;
                    }
                }
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    public void delete(Long accountId) throws IOException {
        Files.deleteIfExists(file(accountId));
        Files.deleteIfExists(loginFile(accountId));
    }

    // ---------- mật khẩu Google + khoá 2FA (để tự điền khi đăng nhập) ----------

    private Path loginFile(Long accountId) {
        return dir.resolve(accountId + ".login");
    }

    /** {password, totp} – thiếu thì không có khoá. */
    public java.util.Properties login(Long accountId) {
        java.util.Properties p = new java.util.Properties();
        Path f = loginFile(accountId);
        if (Files.isRegularFile(f)) {
            try (var r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException ignored) {
                // file hỏng → coi như chưa có
            }
        }
        return p;
    }

    /** Ghi mật khẩu / khoá 2FA; null = giữ nguyên, chuỗi rỗng = xoá. */
    public void putLogin(Long accountId, String password, String totp) throws IOException {
        java.util.Properties p = login(accountId);
        if (password != null) {
            if (password.isEmpty()) p.remove("password");
            else p.setProperty("password", password);
        }
        if (totp != null) {
            if (totp.isBlank()) p.remove("totp");
            else p.setProperty("totp", totp.replaceAll("\\s", ""));
        }
        java.io.StringWriter w = new java.io.StringWriter();
        p.store(w, "Studio Tool – dang nhap Google");
        ark.config.SafeFiles.writeDurable(loginFile(accountId), w.toString());
    }

    /**
     * Cookie dán vào: chuỗi "a=1; b=2" (header Cookie), có thể kèm "Cookie:" ở đầu hoặc xuống dòng → một dòng "a=1; b=2".
     *
     * @throws IllegalArgumentException nếu không có cặp tên=giá trị nào
     */
    public static String normalize(String raw) {
        if (raw == null) throw new IllegalArgumentException("Chưa dán cookie");
        String s = raw.trim().replaceFirst("(?i)^cookie:\\s*", "");
        StringBuilder out = new StringBuilder();
        for (String part : s.split("[;\\r\\n]+")) {
            String p = part.trim();
            int eq = p.indexOf('=');
            if (eq <= 0) continue;
            if (out.length() > 0) out.append("; ");
            out.append(p.substring(0, eq).trim()).append('=').append(p.substring(eq + 1).trim());
        }
        if (out.length() == 0) throw new IllegalArgumentException("Cookie không hợp lệ – cần dạng tên=giá trị; tên=giá trị");
        return out.toString();
    }
}
