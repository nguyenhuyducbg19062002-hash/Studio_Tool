package ark.service.api888;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import ark.config.Config;
import ark.integration.byteplus.Json;
import lombok.extern.slf4j.Slf4j;

/**
 * Danh sách tài khoản (API key) 888API + tổng số luồng, lưu ở {@code ~/.studio-tool/api888-accounts.json} (key chỉ nằm trên máy này,
 * không trả ra giao diện). Lần đầu: key cũ trong config.properties ({@code api888_key}) thành tài khoản số 1.
 */
@Slf4j
@Component
public class Api888Accounts {
    /** Tình trạng tài khoản: chạy được / hết tiền / key sai. */
    public enum State { OK, NO_MONEY, BAD_KEY }

    public static final class Account {
        public String id;
        public String name;
        public String key;
        public boolean enabled = true;
        /** Số luồng ghim riêng (0 = để app tự chia từ tổng). */
        public int pinned;
        public State state = State.OK;
        public String stateNote;
        public long stateAt;
        /** Số dư lần kiểm gần nhất (null = chưa kiểm). */
        public Double balance;
        public String currency;
        public long balanceAt;
        public long createdAt;

        public String masked() {
            if (key == null || key.length() < 10) return "…";
            return key.substring(0, 5) + "…" + key.substring(key.length() - 4);
        }
    }

    private final Path file;
    private final List<Account> list = new ArrayList<>();
    /** Tổng số luồng cho mọi tài khoản (0 = tự động: {@link #AUTO_PER_ACCOUNT} mỗi tài khoản). */
    private int totalThreads;
    /** Tự động: mỗi tài khoản giữ chừng này ảnh/video gửi đi cùng lúc (888API chạy 2 ảnh/tài khoản, hàng chờ 24). */
    public static final int AUTO_PER_ACCOUNT = 6;

    @Autowired
    public Api888Accounts(Config config) {
        this(Path.of(System.getProperty("user.home"), ".studio-tool", "api888-accounts.json"), config.api888Key());
    }

    public Api888Accounts(Path file, String legacyKey) {
        this.file = file;
        boolean firstRun = !Files.isRegularFile(file);
        load();
        if (firstRun && legacyKey != null && !legacyKey.isBlank()) { // bản trước: 1 key trong config.properties
            add("Tài khoản 1", legacyKey);
        }
    }

    public synchronized List<Account> all() {
        return new ArrayList<>(list);
    }

    public synchronized Account get(String id) {
        for (Account a : list) if (a.id.equals(id)) return a;
        return null;
    }

    public synchronized int totalThreads() {
        return totalThreads;
    }

    public synchronized void setTotalThreads(int n) {
        totalThreads = Math.max(0, Math.min(500, n));
        save();
    }

    /** Thêm tài khoản; trùng key thì trả tài khoản cũ (đổi tên nếu có tên mới). */
    public synchronized Account add(String name, String key) {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("Thiếu API key 888API");
        String k = key.trim();
        for (Account a : list) {
            if (k.equals(a.key)) {
                if (name != null && !name.isBlank()) a.name = name.trim();
                save();
                return a;
            }
        }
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
        a.key = k;
        a.createdAt = System.currentTimeMillis();
        list.add(a);
        save();
        return a;
    }

    /** Một dòng dán vào: "key", "tên | key" hoặc "tên key". */
    public record Line(String name, String key) {}

    public static List<Line> parse(String text) {
        List<Line> out = new ArrayList<>();
        if (text == null) return out;
        for (String raw : text.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] parts = line.split("\\s*[|\\t]\\s*");
            if (parts.length >= 2) out.add(new Line(parts[0].trim(), parts[parts.length - 1].trim()));
            else {
                String[] ws = line.split("\\s+");
                out.add(ws.length >= 2 ? new Line(String.join(" ", java.util.Arrays.copyOf(ws, ws.length - 1)), ws[ws.length - 1]) : new Line(null, line));
            }
        }
        return out;
    }

    public synchronized void update(String id, String name, Boolean enabled, Integer pinned) {
        Account a = require(id);
        if (name != null && !name.isBlank()) a.name = name.trim();
        if (enabled != null) a.enabled = enabled;
        if (pinned != null) a.pinned = Math.max(0, Math.min(200, pinned));
        save();
    }

    public synchronized void remove(String id) {
        list.removeIf(a -> a.id.equals(id));
        save();
    }

    public synchronized void setState(String id, State state, String note) {
        Account a = get(id);
        if (a == null) return;
        if (a.state == state && java.util.Objects.equals(a.stateNote, note)) return;
        a.state = state;
        a.stateNote = note;
        a.stateAt = System.currentTimeMillis();
        save();
    }

    public synchronized void setBalance(String id, Double balance, String currency) {
        Account a = get(id);
        if (a == null) return;
        a.balance = balance;
        a.currency = currency;
        a.balanceAt = System.currentTimeMillis();
        save();
    }

    private Account require(String id) {
        Account a = get(id);
        if (a == null) throw new IllegalArgumentException("Không có tài khoản 888API " + id);
        return a;
    }

    // ---------- lưu / đọc ----------

    private void load() {
        list.clear();
        try {
            if (!Files.isRegularFile(file)) return;
            Object root = Json.parse(Files.readString(file, StandardCharsets.UTF_8));
            totalThreads = Json.path(root, "totalThreads") instanceof Number n ? n.intValue() : 0;
            for (Object x : Json.list(root, "accounts")) {
                Account a = new Account();
                a.id = String.valueOf(Json.str(x, "id"));
                a.name = Json.str(x, "name");
                a.key = Json.str(x, "key");
                a.enabled = !Boolean.FALSE.equals(Json.path(x, "enabled"));
                a.pinned = Json.path(x, "pinned") instanceof Number n ? n.intValue() : 0;
                try {
                    a.state = State.valueOf(String.valueOf(Json.str(x, "state")));
                } catch (Exception e) {
                    a.state = State.OK;
                }
                a.stateNote = Json.str(x, "stateNote");
                a.stateAt = Json.path(x, "stateAt") instanceof Number n ? n.longValue() : 0;
                a.balance = Json.path(x, "balance") instanceof Number n ? n.doubleValue() : null;
                a.currency = Json.str(x, "currency");
                a.balanceAt = Json.path(x, "balanceAt") instanceof Number n ? n.longValue() : 0;
                a.createdAt = Json.path(x, "createdAt") instanceof Number n ? n.longValue() : 0;
                if (a.key != null && !a.key.isBlank()) list.add(a);
            }
        } catch (Exception e) {
            log.warn("Không đọc được {}: {}", file, e.toString());
        }
    }

    private void save() {
        try {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Account a : list) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", a.id);
                m.put("name", a.name);
                m.put("key", a.key);
                m.put("enabled", a.enabled);
                m.put("pinned", a.pinned);
                m.put("state", a.state.name());
                m.put("stateNote", a.stateNote);
                m.put("stateAt", a.stateAt);
                m.put("balance", a.balance);
                m.put("currency", a.currency);
                m.put("balanceAt", a.balanceAt);
                m.put("createdAt", a.createdAt);
                out.add(m);
            }
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("totalThreads", totalThreads);
            root.put("accounts", out);
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, Json.write(root), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warn("Không ghi được {}: {}", file, e.toString());
        }
    }
}
