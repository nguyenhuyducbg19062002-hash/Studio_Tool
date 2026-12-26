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
 * <p>Mỗi tài khoản một hồ sơ Chrome riêng (đăng nhập + extension VPN riêng). Muse giới hạn video THEO TUẦN (5 video từ 21/12/2026, trước là 10; báo
 * "You've reached your weekly video generation limit") → app đếm video trong 7 ngày kể từ video đầu của đợt; Muse báo hết
 * lượt thì khoá tài khoản tới khi hết thời gian chờ (mặc định 7 ngày).
 * Tài khoản "1" dùng hồ sơ cũ ~/.studio-tool/muse-chrome (giữ đăng nhập của bản trước).
 */
@Slf4j
@Component
public class MuseAccounts {
    /** Đợt đếm lượt của Muse: 7 ngày. */
    public static final long WINDOW_MS = 7L * 24 * 3_600_000L;

    /**
     * Một tài khoản Muse. used = video đã tạo trong đợt bắt đầu lúc {@code since} (7 ngày); exhaustedUntil = hết lượt,
     * khoá tới lúc này. {@code day} giữ cho file của bản cũ (không dùng nữa).
     */
    public static final class Account {
        public String id;
        public String name;
        public boolean enabled = true;
        public int used;
        public String day;
        public long exhaustedUntil;
        public String note;
        public long since;
        /** Email tài khoản Muse (để hiển thị / nhận biết). */
        public String email;
        /** Link đọc OTP của email (bên bán cấp) – để người dùng tự mở khi Muse đòi xác minh. */
        public String otpUrl;
        /** Cookie phiên hatch_sess (bí mật, chỉ lưu trên máy này) – app chèn vào hồ sơ Chrome để đăng nhập. */
        public String cookie;
        /** true khi đã chèn cookie vào hồ sơ Chrome và muse.ai nhận đăng nhập. */
        public boolean cookieApplied;
        /** Proxy riêng của tài khoản (host:cổng[:user:pass]); có thì Chrome hồ sơ này đi qua proxy thay cho Urban VPN. */
        public String proxy;
        /** IP mà hồ sơ Chrome đi ra lần kiểm gần nhất (qua Urban VPN), nước của IP đó và lúc kiểm. */
        public String ip;
        public String ipCountry;
        public long ipAt;
        /** Hộp thư Hotmail/Outlook của email (để app đọc mã qua likemmo): mật khẩu, refresh_token, client_id. */
        public String mailPassword;
        public String mailRefreshToken;
        public String mailClientId;
        /** Lúc thêm tài khoản (ms) – để sắp xếp mới nhất / cũ nhất. */
        public long createdAt;
        /** Hàng chờ: số lần đăng nhập / dùng lỗi liền nhau; đủ {@link #MAX_FAILS} thì {@code failed} = bỏ khỏi hàng chờ. */
        public int failCount;
        public boolean failed;

        /** Có đủ refresh_token + client_id để đọc mã qua likemmo. */
        public boolean hasHotmail() {
            return mailRefreshToken != null && !mailRefreshToken.isBlank() && mailClientId != null && !mailClientId.isBlank();
        }
    }

    private final Path file;
    private final List<Account> list = new ArrayList<>();

    public MuseAccounts() {
        // ark.muse.accounts: test trỏ sang file tạm – trước đây test Spring ghi đè muse-accounts.json thật khi app đang mở
        this(System.getProperty("ark.muse.accounts") != null ? Path.of(System.getProperty("ark.muse.accounts"))
                : Path.of(System.getProperty("user.home"), ".studio-tool", "muse-accounts.json"));
    }

    /** Đọc file lỗi (bị khoá / hỏng) và cả bản sao lưu cũng lỗi: không ghi đè file bằng danh sách rỗng / thiếu. */
    private boolean readOnly;

    public MuseAccounts(Path file) {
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
        int id = max + 1;
        // hồ sơ Chrome cũ còn trên đĩa (bản trước xoá tài khoản không xoá hồ sơ) → bỏ qua số đó, không để tài khoản mới
        // mở ra thấy tài khoản Muse cũ đã đăng nhập trong hồ sơ
        while (Files.exists(profileDir(String.valueOf(id)))) id++;
        Account a = new Account();
        a.id = String.valueOf(id);
        a.name = name == null || name.isBlank() ? "Tài khoản " + a.id : name.trim();
        a.day = today();
        a.createdAt = System.currentTimeMillis();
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

    /** Một dòng dán vào: email, link OTP, cookie, proxy; Hotmail thì thêm mật khẩu + refresh_token + client_id. */
    public record Parsed(String email, String otpUrl, String cookie, String proxy, String mailPassword, String mailRefreshToken,
            String mailClientId) {
        public Parsed(String email, String otpUrl, String cookie, String proxy) {
            this(email, otpUrl, cookie, proxy, null, null, null);
        }
    }

    private static final java.util.regex.Pattern GUID =
            java.util.regex.Pattern.compile("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");

    /**
     * Dòng Hotmail kiểu likemmo: "email|mật khẩu|refresh_token|client_id[|proxy]" (client_id là GUID; chấp nhận cả thứ tự
     * client_id trước refresh_token). Không phải dạng này → null.
     */
    static Parsed parseHotmail(String[] parts) {
        if (parts.length < 4 || !parts[0].contains("@")) return null;
        int g = GUID.matcher(parts[2].trim()).matches() ? 2 : GUID.matcher(parts[3].trim()).matches() ? 3 : -1;
        if (g < 0) return null;
        String refresh = parts[g == 2 ? 3 : 2].trim();
        if (refresh.isEmpty()) return null;
        String proxy = null;
        for (int i = 4; i < parts.length; i++) if (proxy == null && MuseProxyRelay.looks(parts[i].trim())) proxy = parts[i].trim();
        return new Parsed(parts[0].trim(), null, null, proxy, parts[1].trim(), refresh, parts[g].trim());
    }

    /**
     * Tách mỗi dòng "email | link-otp | hatch_sess=…" (hoặc chỉ "email | cookie"). Trường cookie giữ nguyên chuỗi dán
     * (có thể là "hatch_sess=…" hoặc nhiều cookie ngăn bởi ';'). Dòng trống / thiếu cookie bị bỏ qua.
     */
    public static List<Parsed> parse(String text) {
        List<Parsed> out = new ArrayList<>();
        if (text == null) return out;
        for (String raw : text.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\s*[|\\t]\\s*");
            Parsed hot = parseHotmail(parts);
            if (hot != null) {
                out.add(hot);
                continue;
            }
            String email = null, otp = null, cookie = null, proxy = null, pass = null;
            for (String p : parts) {
                String v = p.trim();
                if (v.isEmpty()) continue;
                // proxy riêng: host:cổng, host:cổng:user:pass, user:pass@host:cổng (link OTP có "?" nên không nhầm)
                if (proxy == null && !v.contains("hatch_sess=") && !v.contains("?") && MuseProxyRelay.looks(v)) {
                    proxy = v;
                    continue;
                }
                if (cookie == null && (v.contains("hatch_sess=") || (!v.contains("@") && !v.startsWith("http") && v.length() > 40))) {
                    cookie = v;
                } else if (email == null && v.contains("@")) {
                    email = v;
                } else if (otp == null && v.startsWith("http")) {
                    otp = v;
                } else if (pass == null && !v.startsWith("http") && !v.contains("@")) {
                    pass = v; // mật khẩu / PIN hộp thư (tempmail.plus) – lưu để đọc mã khi hộp thư có khoá
                }
            }
            // nhận nếu có cookie (đăng nhập bằng cookie) HOẶC có email (đăng nhập bằng OTP qua link hộp thư)
            if (cookie == null && (email == null || email.isBlank())) continue;
            out.add(new Parsed(email, otp, cookie, proxy, pass, null, null));
        }
        return out;
    }

    /** Thêm tài khoản từ email + cookie; trùng email thì cập nhật cookie của tài khoản cũ. */
    public synchronized Account addWithCookie(String email, String otpUrl, String cookie, String proxy) {
        Account a = addWithCookie(email, otpUrl, cookie);
        if (proxy != null && !proxy.isBlank()) {
            a.proxy = proxy.trim();
            save();
        }
        return a;
    }

    /** Thêm / cập nhật tài khoản từ một dòng đã tách (trùng email thì cập nhật tài khoản cũ). */
    public synchronized Account addParsed(Parsed p) {
        Account a = addWithCookie(p.email(), p.otpUrl(), p.cookie(), p.proxy());
        if (p.mailPassword() != null && p.mailRefreshToken() == null) {
            a.mailPassword = p.mailPassword();
            save();
        }
        if (p.mailRefreshToken() != null) {
            a.mailPassword = p.mailPassword();
            a.mailRefreshToken = p.mailRefreshToken();
            a.mailClientId = p.mailClientId();
            save();
        }
        return a;
    }

    /** Đặt / bỏ proxy riêng của tài khoản (null hoặc trống = bỏ, quay về Urban VPN / proxy chung). */
    public synchronized void setProxy(String id, String proxy) {
        Account a = get(id);
        if (a == null) return;
        a.proxy = proxy == null || proxy.isBlank() ? null : proxy.trim();
        save();
    }

    public synchronized Account addWithCookie(String email, String otpUrl, String cookie) {
        Account a = null;
        if (email != null) {
            for (Account x : list) if (email.equalsIgnoreCase(x.email)) { a = x; break; }
        }
        if (a == null) {
            a = add(email != null && !email.isBlank() ? email : null);
        }
        a.email = email;
        // Dán lại dòng thiếu cookie / link OTP (vd chỉ email + proxy): giữ cái đã có, không xoá đăng nhập đang dùng
        if (otpUrl != null && !otpUrl.isBlank()) a.otpUrl = otpUrl;
        if (cookie != null && !cookie.isBlank() && !cookie.equals(a.cookie)) {
            a.cookie = cookie;
            a.cookieApplied = false;
        }
        save();
        return a;
    }

    public synchronized void setCookieApplied(String id, boolean ok, String note) {
        Account a = get(id);
        if (a == null) return;
        a.cookieApplied = ok;
        a.note = ok ? null : note; // đăng nhập được thì xoá ghi chú lỗi cũ
        if (ok) {
            a.failCount = 0;
            a.failed = false;
        }
        save();
    }

    /** Hàng chờ: tài khoản đăng nhập / dùng lỗi. Lỗi {@link #MAX_FAILS} lần liền → {@code failed} (không tự thử lại nữa). */
    public synchronized void markFailed(String id, String note) {
        Account a = get(id);
        if (a == null) return;
        a.cookieApplied = false;
        a.failCount++;
        a.failed = a.failCount >= MAX_FAILS;
        a.note = note;
        save();
    }

    /** Hàng chờ: đã xoá hồ sơ Chrome của tài khoản (hết lượt / lỗi) → lần dùng sau phải đăng nhập lại. */
    public synchronized void retired(String id, String note) {
        Account a = get(id);
        if (a == null) return;
        a.cookieApplied = false;
        a.ip = null;
        a.ipCountry = null;
        a.ipAt = 0;
        if (note != null) a.note = note;
        save();
    }

    /** Số lần lỗi liền nhau thì bỏ tài khoản khỏi hàng chờ. */
    public static final int MAX_FAILS = 2;

    /** Tài khoản app tự đăng nhập được (cookie, hoặc email + hộp thư đọc mã) → được đưa vào hàng chờ / xoá hồ sơ khi hết lượt. */
    public static boolean canRotate(Account a) {
        return (a.cookie != null && !a.cookie.isBlank()) || ark.service.muse.MuseMailboxes.canLogin(a);
    }

    /** Đang dùng: đã đăng nhập, còn lượt. */
    public static boolean active(Account a) {
        return a.enabled && a.cookieApplied && !exhausted(a);
    }

    /** Đang chờ trong hàng: tự đăng nhập được, chưa đăng nhập, còn lượt, chưa bị bỏ vì lỗi. */
    public static boolean waiting(Account a) {
        return a.enabled && canRotate(a) && !a.cookieApplied && !exhausted(a) && !a.failed;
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
        a.since = 0;
        a.exhaustedUntil = 0;
        a.note = null;
        a.failCount = 0;
        a.failed = false;
        a.day = today();
        save();
    }

    /** Thêm một video đã tạo xong; đủ giới hạn thì khoá tài khoản tới hết thời gian chờ. */
    public synchronized void countVideo(String id, int limit, long cooldownMs) {
        Account a = get(id);
        if (a == null) return;
        if (a.used == 0 || a.since == 0) a.since = System.currentTimeMillis();
        a.used++;
        if (limit > 0 && a.used >= limit && a.exhaustedUntil < System.currentTimeMillis()) {
            a.exhaustedUntil = System.currentTimeMillis() + cooldownMs;
            a.note = "Hết lượt: đã tạo đủ " + limit + " video trong tuần";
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

    /** Ghi IP vừa đọc được của hồ sơ; trả về các tài khoản khác đang ra CÙNG IP (kiểm trong 6 giờ qua). */
    public synchronized List<String> setIp(String id, String ip, String country) {
        List<String> same = new ArrayList<>();
        Account a = get(id);
        if (a == null || ip == null || ip.isBlank()) return same;
        a.ip = ip;
        a.ipCountry = country;
        a.ipAt = System.currentTimeMillis();
        for (Account o : list) {
            if (o != a && ip.equals(o.ip) && a.ipAt - o.ipAt < 6 * 3_600_000L) same.add(o.name != null ? o.name : o.id);
        }
        save();
        return same;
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

    /** Hết đợt 7 ngày (và không còn bị khoá) → đếm lại từ 0. */
    private void rollDay() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Account a : list) {
            if (a.used > 0 && a.since > 0 && now - a.since >= WINDOW_MS && a.exhaustedUntil <= now) {
                a.used = 0;
                a.since = 0;
                changed = true;
            }
            if (a.used > 0 && a.since == 0) { // file bản cũ (đếm theo ngày) → bắt đầu đợt từ bây giờ
                a.since = now;
                changed = true;
            }
            if (a.exhaustedUntil > 0 && a.exhaustedUntil <= now && a.note != null && a.note.startsWith("Hết lượt")) {
                a.used = 0; // hết khoá → đợt mới
                a.since = 0;
                a.exhaustedUntil = 0;
                a.note = null;
                changed = true;
            }
        }
        if (changed) save();
    }

    private Path backup() {
        return file.resolveSibling(file.getFileName() + ".bak");
    }

    /** Bản dự phòng theo thứ tự thử: .bak, rồi bản chụp mỗi ngày (SafeFiles.dailySnapshot) mới nhất trước. */
    private List<Path> fallbacks() {
        List<Path> out = new ArrayList<>();
        if (Files.isRegularFile(backup())) out.add(backup());
        List<Path> days = new ArrayList<>();
        try (var ds = Files.newDirectoryStream(file.toAbsolutePath().getParent(), file.getFileName() + ".ngay-*")) {
            for (Path p : ds) days.add(p);
        } catch (IOException ignored) {
            // không liệt kê được
        }
        days.sort(java.util.Comparator.reverseOrder());
        out.addAll(days);
        return out;
    }

    /** File chính và mọi bản dự phòng đều toàn byte 0 (hỏng do máy tắt ngang) – không có nội dung nào cần bảo vệ. */
    private boolean allZeroFilled() {
        if (!ark.config.SafeFiles.zeroFilled(file)) return false;
        for (Path p : fallbacks()) if (!ark.config.SafeFiles.zeroFilled(p)) return false;
        return true;
    }

    /** Đọc JSON danh sách tài khoản; thử lại vài lần (diệt virus hay khoá file chốc lát). Không phải mảng = hỏng. */
    private static List<?> readList(Path f) throws Exception {
        Exception last = null;
        for (int i = 0; i < 3; i++) {
            try {
                String text = Files.readString(f, StandardCharsets.UTF_8);
                if (text.startsWith("﻿")) text = text.substring(1);
                if (text.isBlank()) throw new IOException("file trống");
                if (Json.parse(text) instanceof List<?> l) return l;
                throw new IOException("không phải danh sách tài khoản");
            } catch (Exception e) {
                last = e;
                Thread.sleep(400);
            }
        }
        throw last;
    }

    private static boolean readableQuick(Path f) {
        try {
            return Json.parse(Files.readString(f, StandardCharsets.UTF_8).replaceFirst("^﻿", "")) instanceof List<?>;
        } catch (Exception e) {
            return false;
        }
    }

    private void load() {
        list.clear();
        boolean existed = Files.isRegularFile(file);
        boolean zeroReset = false;
        readOnly = false;
        try {
            if (Files.isRegularFile(file)) {
                List<?> parsed;
                try {
                    parsed = readList(file);
                } catch (Exception bad) {
                    try {
                        Files.copy(file, file.resolveSibling(file.getFileName() + ".hong-" + System.currentTimeMillis()));
                    } catch (IOException ignored) {
                        // giữ file hỏng để xem lại nếu chép được
                    }
                    parsed = null;
                    for (Path alt : fallbacks()) { // .bak rồi các bản chụp mỗi ngày, mới trước
                        try {
                            parsed = readList(alt);
                            log.warn("Không đọc được {} ({}) – dùng bản {}", file, bad.toString(), alt.getFileName());
                            break;
                        } catch (Exception ignored) {
                            // thử bản kế
                        }
                    }
                    if (parsed == null) {
                        if (!allZeroFilled()) throw bad;
                        // 26/12/2026: máy tắt ngang → file chính và .bak toàn byte 0, không còn gì để giữ. Khoá ghi (như khi file
                        // sửa tay bị sai) chỉ làm trang Muse không lưu được gì. Đã cất bản hỏng (.hong-…) → bắt đầu danh sách mới.
                        log.error("{} và bản sao lưu đều toàn byte 0 (máy tắt ngang lúc đang ghi) – không khôi phục được, bắt đầu danh sách"
                                + " trống; nhập lại tài khoản ở trang Muse", file);
                        parsed = List.of();
                        zeroReset = true;
                    }
                }
                Object o = parsed;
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
                        a.since = Json.path(x, "since") instanceof Number n ? n.longValue() : 0;
                        a.email = Json.str(x, "email");
                        a.otpUrl = Json.str(x, "otpUrl");
                        a.cookie = Json.str(x, "cookie");
                        a.cookieApplied = Boolean.TRUE.equals(Json.path(x, "cookieApplied"));
                        a.proxy = Json.str(x, "proxy");
                        a.ip = Json.str(x, "ip");
                        a.ipCountry = Json.str(x, "ipCountry");
                        a.ipAt = Json.path(x, "ipAt") instanceof Number n ? n.longValue() : 0;
                        a.mailPassword = Json.str(x, "mailPassword");
                        a.mailRefreshToken = Json.str(x, "mailRefreshToken");
                        a.mailClientId = Json.str(x, "mailClientId");
                        a.createdAt = Json.path(x, "createdAt") instanceof Number n ? n.longValue() : 0;
                        if (a.createdAt <= 0) a.createdAt = ark.service.muse.MuseProfiles.createdAt(a.id); // tài khoản bản cũ
                        a.failCount = Json.path(x, "failCount") instanceof Number n ? n.intValue() : 0;
                        a.failed = Boolean.TRUE.equals(Json.path(x, "failed"));
                        list.add(a);
                    }
                }
            }
        } catch (Exception e) {
            readOnly = true;
            list.clear();
            log.error("Không đọc được {} và bản sao lưu: {} – KHÔNG ghi đè file (sửa / khôi phục file rồi mở lại app)", file, e.toString());
        }
        boolean fixed = false;
        for (Account a : list) {
            if (a.email != null && a.email.contains("\t")) {
                List<Parsed> rows = parse(a.email);
                if (rows.isEmpty()) continue;
                Parsed r = rows.get(0);
                if (a.name == null || a.name.equals(a.email)) a.name = r.email();
                a.email = r.email();
                if (a.otpUrl == null || a.otpUrl.contains("\t")) a.otpUrl = r.otpUrl();
                if (a.mailPassword == null) a.mailPassword = r.mailPassword();
                fixed = true;
            }
        }
        if (fixed || zeroReset) save(); // zeroReset: ghi ngay danh sách trống hợp lệ thay cho file toàn byte 0
        if (list.isEmpty() && !existed) { // lần đầu: bản trước chỉ có một tài khoản (hồ sơ muse-chrome) → thành tài khoản 1
            Account a = new Account();
            a.id = "1";
            a.name = "Tài khoản 1";
            a.day = today();
            list.add(a);
            save();
        }
    }

    private void save() {
        if (readOnly) {
            log.error("Bỏ qua ghi {}: lúc mở app không đọc được file – tránh ghi đè mất tài khoản", file);
            return;
        }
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
                m.put("since", a.since);
                m.put("email", a.email);
                m.put("otpUrl", a.otpUrl);
                m.put("cookie", a.cookie);
                m.put("cookieApplied", a.cookieApplied);
                m.put("proxy", a.proxy);
                m.put("ip", a.ip);
                m.put("ipCountry", a.ipCountry);
                m.put("ipAt", a.ipAt);
                m.put("mailPassword", a.mailPassword);
                m.put("mailRefreshToken", a.mailRefreshToken);
                m.put("mailClientId", a.mailClientId);
                m.put("createdAt", a.createdAt);
                if (a.failCount > 0) m.put("failCount", a.failCount);
                if (a.failed) m.put("failed", true);
                out.add(m);
            }
            if (Files.isRegularFile(file) && readableQuick(file)) {
                ark.config.SafeFiles.copyDurable(file, backup()); // bản trước (đọc được) = sao lưu
                ark.config.SafeFiles.dailySnapshot(file, 7); // thêm 1 bản mỗi ngày (giữ 7 ngày) – không hỏng cùng lúc với .bak
            }
            ark.config.SafeFiles.writeDurable(file, Json.write(out)); // ép xuống ổ đĩa rồi mới đổi tên – máy tắt ngang không ra file toàn byte 0
        } catch (IOException e) {
            log.warn("Không ghi được {}: {}", file, e.toString());
        }
    }
}
