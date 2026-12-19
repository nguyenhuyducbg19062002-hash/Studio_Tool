package ark.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import ark.integration.byteplus.Json;
import lombok.extern.slf4j.Slf4j;

/**
 * Danh sách tài khoản Muse + lượt đã dùng, lưu ở ~/.studio-tool/muse-accounts.json.
 *
 * <p>Mỗi tài khoản một hồ sơ Chrome riêng (đăng nhập + extension VPN riêng). Mỗi tài khoản Muse chỉ tạo được một số video
 * (mặc định 10) → app đếm video đã tạo trong ngày; Muse báo hết lượt thì khoá tài khoản tới khi hết thời gian chờ.
 * Tài khoản "1" dùng hồ sơ cũ ~/.studio-tool/muse-chrome (giữ đăng nhập của bản trước).
 */
@Slf4j
@Component
public class MuseAccounts {
    /** Một tài khoản Muse. used = video đã tạo trong ngày {@code day}; exhaustedUntil = Muse báo hết lượt, khoá tới lúc này. */
    public static final class Account {
        public String id;
        public String name;
        public boolean enabled = true;
        public int used;
        public String day;
        public long exhaustedUntil;
        public String note;
    }

    private final Path file;
    private final List<Account> list = new ArrayList<>();

    public MuseAccounts() {
        this(Path.of(System.getProperty("user.home"), ".studio-tool", "muse-accounts.json"));
    }

    MuseAccounts(Path file) {
        this.file = file;
        load();
    }

    /** Hồ sơ Chrome của tài khoản. */
    public static Path profileDir(String id) {
        Path base = Path.of(System.getProperty("user.home"), ".studio-tool");
        return "1".equals(id) ? base.resolve("muse-chrome") : base.resolve("muse-chrome-" + id);
    }

    public synchronized List<Account> all() {
        rollDay();
        return new ArrayList<>(list);
    }

    public synchronized Account get(String id) {
        rollDay();
        for (Account a : list) if (a.id.equals(id)) return a;
        return null;
    }

    public synchronized Account add(String name) {
        int max = 0;
        for (Account a : list) {
            try {
                max = Math.max(max, Integer.parseInt(a.id));
            } catch (NumberFormatException ignored) {
                // id không phải số
            }
        }
        Account a = new Account();
        a.id = String.valueOf(max + 1);
        a.name = name == null || name.isBlank() ? "Tài khoản " + a.id : name.trim();
        a.day = today();
        list.add(a);
        save();
        return a;
    }

    public synchronized void update(String id, String name, Boolean enabled) {
        Account a = get(id);
        if (a == null) throw new IllegalArgumentException("Không có tài khoản Muse " + id);
        if (name != null && !name.isBlank()) a.name = name.trim();
        if (enabled != null) a.enabled = enabled;
        save();
    }

    public synchronized void remove(String id) {
        list.removeIf(a -> a.id.equals(id));
        save();
    }

    /** Xoá lượt đã dùng + bỏ khoá hết lượt (người dùng biết Muse đã cho lượt mới). */
    public synchronized void reset(String id) {
        Account a = get(id);
        if (a == null) return;
        a.used = 0;
        a.exhaustedUntil = 0;
        a.note = null;
        a.day = today();
        save();
    }

    /** Thêm một video đã tạo xong; đủ giới hạn thì khoá tài khoản tới hết thời gian chờ. */
    public synchronized void countVideo(String id, int limit, long cooldownMs) {
        Account a = get(id);
        if (a == null) return;
        a.used++;
        if (limit > 0 && a.used >= limit && a.exhaustedUntil < System.currentTimeMillis()) {
            a.exhaustedUntil = System.currentTimeMillis() + cooldownMs;
            a.note = "Đã tạo đủ " + limit + " video";
        }
        save();
    }

    /** Muse báo hết lượt: khoá tài khoản. */
    public synchronized void markExhausted(String id, long cooldownMs, String note) {
        Account a = get(id);
        if (a == null) return;
        a.exhaustedUntil = System.currentTimeMillis() + cooldownMs;
        a.note = note;
        save();
    }

    public synchronized void setNote(String id, String note) {
        Account a = get(id);
        if (a == null) return;
        a.note = note;
        save();
    }

    public static boolean exhausted(Account a) {
        return a.exhaustedUntil > System.currentTimeMillis();
    }

    // ---------- lưu / đọc ----------

    private static String today() {
        return LocalDate.now().toString();
    }

    /** Sang ngày mới: đếm lại từ 0 (khoá hết lượt vẫn giữ tới exhaustedUntil). */
    private void rollDay() {
        String t = today();
        boolean changed = false;
        for (Account a : list) {
            if (!t.equals(a.day)) {
                a.day = t;
                a.used = 0;
                changed = true;
            }
        }
        if (changed) save();
    }

    private void load() {
        list.clear();
        try {
            if (Files.isRegularFile(file)) {
                Object o = Json.parse(Files.readString(file, StandardCharsets.UTF_8));
                if (o instanceof List<?> l) {
                    for (Object x : l) {
                        Account a = new Account();
                        a.id = String.valueOf(Json.str(x, "id"));
                        a.name = Json.str(x, "name");
                        a.enabled = !Boolean.FALSE.equals(Json.path(x, "enabled"));
                        a.used = Json.path(x, "used") instanceof Number n ? n.intValue() : 0;
                        a.day = Json.str(x, "day");
                        a.exhaustedUntil = Json.path(x, "exhaustedUntil") instanceof Number n ? n.longValue() : 0;
                        a.note = Json.str(x, "note");
                        list.add(a);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Không đọc được {}: {}", file, e.toString());
        }
        if (list.isEmpty()) { // bản trước chỉ có một tài khoản (hồ sơ muse-chrome) → thành tài khoản 1
            Account a = new Account();
            a.id = "1";
            a.name = "Tài khoản 1";
            a.day = today();
            list.add(a);
            save();
        }
    }

    private void save() {
        try {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Account a : list) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", a.id);
                m.put("name", a.name);
                m.put("enabled", a.enabled);
                m.put("used", a.used);
                m.put("day", a.day);
                m.put("exhaustedUntil", a.exhaustedUntil);
                m.put("note", a.note);
                out.add(m);
            }
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, Json.write(out), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warn("Không ghi được {}: {}", file, e.toString());
        }
    }
}
