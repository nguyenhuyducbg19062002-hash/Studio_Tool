package ark.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ark.config.Config;
import ark.service.MuseAccounts;
import ark.service.MuseProxyRelay;
import ark.service.MuseService;
import lombok.RequiredArgsConstructor;

/**
 * REST tài khoản Muse (muse.ai): cài đặt chung, thêm / nhập / xoá tài khoản (kèm hồ sơ Chrome), proxy, VPN, đăng nhập.
 * Giữ đường dẫn cũ {@code /api/v1/settings/muse/...} để giao diện bản trước vẫn chạy.
 */
@RestController
@RequestMapping("/api/v1/settings/muse")
@RequiredArgsConstructor
public class MuseController {
    private final MuseService muse;
    private final MuseAccounts museAccounts;
    private final Config config;

    /** Muse: cài đặt chung + danh sách tài khoản (check=true: kiểm tra đăng nhập các tài khoản đang mở Chrome). */
    @GetMapping("/status")
    public Map<String, Object> status(@RequestParam(defaultValue = "false") boolean check) {
        return muse.status(check);
    }

    /** Muse: lưu {proxy, maxParallel, limit, cooldownHours}. Đổi proxy thì tắt các Chrome Muse để lần sau mở lại qua proxy mới. */
    @PutMapping
    public Map<String, Object> save(@RequestBody Map<String, Object> body) throws Exception {
        if (body.containsKey("proxy")) {
            String proxy = String.valueOf(body.get("proxy") == null ? "" : body.get("proxy")).trim().replaceFirst("^https?://", "");
            if (!proxy.isEmpty() && !proxy.matches("[A-Za-z0-9_.-]+:[0-9]{2,5}")) throw new IllegalArgumentException("Proxy phải dạng host:cổng, vd 127.0.0.1:8080");
            if (!proxy.equals(config.museProxy())) muse.closeAll();
            config.setMuseProxy(proxy);
        }
        if (body.get("maxParallel") instanceof Number n) config.setMuseMaxParallel(n.intValue());
        if (body.get("limit") instanceof Number n) config.setMuseVideoLimit(n.intValue());
        if (body.get("cooldownHours") instanceof Number n) config.setMuseCooldownHours(n.intValue());
        if (body.get("rotate") instanceof Boolean b) config.setMuseRotate(b);
        if (body.get("activeLimit") instanceof Number n) config.setMuseActiveLimit(n.intValue());
        if (body.get("rotateParallel") instanceof Number n) config.setMuseRotateParallel(n.intValue());
        config.save();
        return muse.status(false);
    }

    /** Muse: thêm tài khoản {name} → mở Chrome hồ sơ mới (muse.ai + trang cài Urban VPN) để đăng nhập. */
    @PostMapping("/accounts")
    public Map<String, Object> add(@RequestBody(required = false) Map<String, String> body) throws Exception {
        MuseAccounts.Account a = museAccounts.add(body == null ? null : body.get("name"));
        muse.createProfile(a.id);
        muse.openForLogin(a.id);
        return muse.status(false);
    }

    /**
     * Muse: dán nhiều tài khoản, mỗi dòng "email | link-otp | hatch_sess=…". Tạo / cập nhật tài khoản (chưa mở Chrome);
     * đăng nhập bằng cookie làm riêng ở /muse/accounts/{id}/login để không treo request khi có nhiều tài khoản.
     */
    @PostMapping("/accounts/import")
    public Map<String, Object> importAccounts(@RequestBody Map<String, String> body) {
        List<MuseAccounts.Parsed> rows = MuseAccounts.parse(body == null ? null : body.get("text"));
        if (rows.isEmpty()) throw new IllegalArgumentException("Không đọc được tài khoản nào – mỗi dòng: email | link-otp, email | hatch_sess=…, "
                + "hoặc Hotmail email|pass|refresh_token|client_id");
        for (MuseAccounts.Parsed r : rows) {
            boolean isNew = r.email() == null || museAccounts.all().stream().noneMatch(x -> r.email().equalsIgnoreCase(x.email));
            MuseAccounts.Account a = museAccounts.addParsed(r);
            // mỗi tài khoản một hồ sơ Chrome riêng, tạo ngay khi thêm. Bật hàng chờ thì để hàng chờ tạo khi tới lượt (100 tài
            // khoản không tạo sẵn 100 hồ sơ + 100 bản Urban VPN)
            if (isNew && !(config.museRotate() && MuseAccounts.canRotate(a))) muse.createProfile(a.id);
        }
        Map<String, Object> m = muse.status(false);
        m.put("imported", rows.size());
        return m;
    }

    /** Muse: tự làm hết cho 1 tài khoản – cài VPN (hoặc dùng proxy riêng) → bật US → đăng nhập (cookie / tự nhập mã OTP). */
    @PostMapping("/accounts/{id}/setup")
    public Map<String, Object> setup(@PathVariable String id) throws Exception {
        Map<String, Object> res = muse.setup(id);
        Map<String, Object> m = muse.status(false);
        m.putAll(res);
        return m;
    }

    /** Muse: đặt proxy riêng cho 1 tài khoản {proxy} (trống = bỏ). Đóng Chrome của tài khoản để lần mở sau nhận proxy mới. */
    @PutMapping("/accounts/{id}/proxy")
    public Map<String, Object> setProxy(@PathVariable String id,
                                                      @RequestBody Map<String, String> body) {
        String v = body == null ? null : body.get("proxy");
        if (v != null && !v.isBlank() && !MuseProxyRelay.looks(v))
            throw new IllegalArgumentException("Proxy sai dạng: " + v + " – cần host:cổng, host:cổng:user:pass hoặc user:pass@host:cổng");
        museAccounts.setProxy(id, v);
        muse.closeBrowser(id);
        return muse.status(false);
    }

    /**
     * Muse: dán danh sách proxy (mỗi dòng 1) → chia lần lượt cho các tài khoản theo thứ tự trong bảng ({onlyEmpty}: chỉ tài
     * khoản chưa có proxy). Ít proxy hơn tài khoản thì dừng ở proxy cuối (không dùng chung 1 proxy cho 2 tài khoản).
     */
    @PostMapping("/accounts/proxies")
    public Map<String, Object> assignProxies(@RequestBody Map<String, Object> body) {
        String text = body == null || body.get("text") == null ? "" : String.valueOf(body.get("text"));
        boolean onlyEmpty = body != null && Boolean.TRUE.equals(body.get("onlyEmpty"));
        List<String> list = new ArrayList<>();
        List<String> bad = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String v = line.trim();
            if (v.isEmpty()) continue;
            if (MuseProxyRelay.looks(v)) list.add(v);
            else bad.add(v);
        }
        if (list.isEmpty()) throw new IllegalArgumentException("Không đọc được proxy nào – mỗi dòng: host:cổng hoặc host:cổng:user:pass");
        int i = 0, assigned = 0;
        for (MuseAccounts.Account a : museAccounts.all()) {
            if (i >= list.size()) break;
            if (onlyEmpty && a.proxy != null && !a.proxy.isBlank()) continue;
            museAccounts.setProxy(a.id, list.get(i++));
            muse.closeBrowser(a.id);
            assigned++;
        }
        Map<String, Object> m = muse.status(false);
        m.put("assigned", assigned);
        m.put("proxies", list.size());
        m.put("bad", bad);
        return m;
    }

    /** Muse: mở Chrome của mọi tài khoản để cài Urban VPN (bước làm trước khi đăng nhập). */
    @PostMapping("/accounts/open-all")
    public Map<String, Object> openAll() throws Exception {
        int n = muse.openAllForVpn();
        Map<String, Object> m = muse.status(false);
        m.put("opened", n);
        return m;
    }

    /** Muse: đăng nhập tài khoản bằng cookie đã lưu (chèn vào hồ sơ Chrome riêng, mở muse.ai, kiểm tra ô nhắn tin). */
    @PostMapping("/accounts/{id}/login")
    public Map<String, Object> login(@PathVariable String id) throws Exception {
        MuseAccounts.Account a = museAccounts.get(id);
        if (a == null) throw new IllegalArgumentException("Không có tài khoản Muse " + id);
        boolean byCookie = a.cookie != null && !a.cookie.isBlank();
        boolean byOtp = ark.service.muse.MuseMailboxes.canLogin(a);
        if (!byCookie && !byOtp) throw new IllegalArgumentException(a.name + " chưa có cookie, link OTP hoặc Hotmail – dán lại ở ô nhập tài khoản");
        boolean ok;
        try {
            ok = byCookie ? muse.applyCookie(id, a.cookie) : muse.loginWithMail(id);
        } catch (Exception e) {
            museAccounts.setCookieApplied(id, false, "Lỗi đăng nhập: " + ark.exception.GlobalExceptionHandler.describe(e));
            throw e;
        }
        museAccounts.setCookieApplied(id, ok, ok ? null : (byCookie ? "Cookie không đăng nhập được – xin cookie mới" : "Đăng nhập OTP không xong – thử lại"));
        Map<String, Object> m = muse.status(false);
        m.put("loggedIn", ok);
        return m;
    }

    /** Muse: sửa tài khoản {name, enabled}. */
    @PutMapping("/accounts/{id}")
    public Map<String, Object> edit(@PathVariable String id,
                                                  @RequestBody Map<String, Object> body) {
        museAccounts.update(id, body.get("name") == null ? null : String.valueOf(body.get("name")),
                body.get("enabled") instanceof Boolean b ? b : null);
        return muse.status(false);
    }

    /** Muse: mở Chrome của tài khoản để đăng nhập / bật VPN. */
    @PostMapping("/accounts/{id}/open")
    public Map<String, Object> open(@PathVariable String id) throws Exception {
        muse.openForLogin(id);
        return muse.status(false);
    }

    /** Muse: tự cài Urban VPN cho tài khoản (chép từ hồ sơ đã có VPN; chỉ dùng cho hồ sơ chưa đăng nhập). */
    @PostMapping("/accounts/{id}/install-vpn")
    public Map<String, Object> installVpn(@PathVariable String id) throws Exception {
        Map<String, Object> res = muse.installVpn(id);
        Map<String, Object> m = muse.status(false);
        m.putAll(res);
        return m;
    }

    /** Muse: bật Urban VPN (nối US) cho một tài khoản. */
    @PostMapping("/accounts/{id}/connect-vpn")
    public Map<String, Object> connectVpn(@PathVariable String id) throws Exception {
        boolean ok = muse.connectVpn(id);
        Map<String, Object> m = muse.status(false);
        m.put("connected", ok);
        return m;
    }

    /** Muse: bật Urban VPN cho tất cả tài khoản đã cài. */
    @PostMapping("/accounts/connect-vpn-all")
    public Map<String, Object> connectVpnAll() throws Exception {
        int[] r = muse.connectVpnAll(msg -> {});
        Map<String, Object> m = muse.status(false);
        m.put("connectedOk", r[0]);
        m.put("connectedTotal", r[1]);
        return m;
    }

    /** Muse: đặt lại lượt đã dùng / bỏ khoá hết lượt. */
    @PostMapping("/accounts/{id}/reset")
    public Map<String, Object> reset(@PathVariable String id) {
        museAccounts.reset(id);
        return muse.status(false);
    }

    /** Muse: xoá tài khoản khỏi app cùng hồ sơ Chrome của nó (tắt Chrome trước). */
    @DeleteMapping("/accounts/{id}")
    public Map<String, Object> delete(@PathVariable String id) {
        return deleted(muse.deleteAccounts(List.of(id)));
    }

    /** Muse: dọn hồ sơ Chrome thừa (của tài khoản đã xoá ở bản cũ) – tránh tài khoản mới mở ra thấy đăng nhập cũ. */
    @PostMapping("/accounts/clean-profiles")
    public Map<String, Object> cleanProfiles() {
        int[] r = muse.cleanOrphanProfiles();
        Map<String, Object> m = muse.status(false);
        m.put("cleaned", r[0]);
        m.put("left", r[1]);
        return m;
    }

    /** Muse: xoá nhiều tài khoản đã chọn {ids: [...]} cùng hồ sơ Chrome. */
    @PostMapping("/accounts/delete")
    public Map<String, Object> deleteMany(@RequestBody Map<String, List<String>> body) {
        List<String> ids = body == null || body.get("ids") == null ? List.of() : body.get("ids");
        if (ids.isEmpty()) throw new IllegalArgumentException("Chưa chọn tài khoản nào");
        return deleted(muse.deleteAccounts(ids));
    }

    private Map<String, Object> deleted(List<String> problems) {
        Map<String, Object> m = muse.status(false);
        m.put("problems", problems);
        return m;
    }
}
