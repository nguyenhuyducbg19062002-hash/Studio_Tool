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

    public String get(Long accountId) {
        try {
            return has(accountId) ? Files.readString(file(accountId), StandardCharsets.UTF_8).trim() : null;
        } catch (IOException e) {
            return null;
        }
    }

    public void put(Long accountId, String cookie) throws IOException {
        Files.createDirectories(dir);
        Path tmp = dir.resolve(accountId + ".txt.tmp");
        Files.writeString(tmp, normalize(cookie), StandardCharsets.UTF_8);
        Files.move(tmp, file(accountId), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public void delete(Long accountId) throws IOException {
        Files.deleteIfExists(file(accountId));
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
