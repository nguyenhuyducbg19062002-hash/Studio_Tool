package ark.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ark.service.api888.Api888Accounts;
import ark.service.api888.Api888Pool;
import lombok.RequiredArgsConstructor;

/**
 * REST tài khoản 888API (nhiều API key chạy song song): danh sách + luồng được chia / đang chạy, nhập nhiều key, ghim luồng,
 * bật / tắt, xoá, đặt tổng số luồng, kiểm số dư. Key không bao giờ trả ra (chỉ dạng che).
 */
@RestController
@RequestMapping("/api/v1/api888/accounts")
@RequiredArgsConstructor
public class Api888AccountController {
    private final Api888Accounts accounts;
    private final Api888Pool pool;

    @GetMapping
    public Map<String, Object> list() {
        Map<String, Integer> quotas = pool.quotas();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Api888Accounts.Account a : accounts.all()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", a.id);
            x.put("name", a.name);
            x.put("key", a.masked());
            x.put("enabled", a.enabled);
            x.put("pinned", a.pinned);
            x.put("state", a.state.name());
            x.put("stateNote", a.stateNote);
            x.put("stateAt", a.stateAt > 0 ? a.stateAt : null);
            x.put("balance", a.balance);
            x.put("currency", a.currency);
            x.put("balanceAt", a.balanceAt > 0 ? a.balanceAt : null);
            x.put("createdAt", a.createdAt > 0 ? a.createdAt : null);
            x.put("threads", quotas.getOrDefault(a.id, 0));
            x.put("runningImages", pool.used(a.id, Api888Pool.Kind.IMAGE));
            x.put("runningVideos", pool.used(a.id, Api888Pool.Kind.VIDEO));
            rows.add(x);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalThreads", accounts.totalThreads());
        m.put("autoPerAccount", Api888Accounts.AUTO_PER_ACCOUNT);
        m.put("capacity", pool.capacity());
        m.put("accounts", rows);
        return m;
    }

    /** Dán nhiều key: mỗi dòng "key" hoặc "tên | key". Trùng key thì giữ tài khoản cũ. Nhập xong kiểm số dư các tài khoản mới. */
    @PostMapping("/import")
    public Map<String, Object> importKeys(@RequestBody Map<String, String> body) {
        List<Api888Accounts.Line> lines = Api888Accounts.parse(body == null ? null : body.get("text"));
        if (lines.isEmpty()) throw new IllegalArgumentException("Không đọc được API key nào – mỗi dòng: key, hoặc tên | key");
        int before = accounts.all().size();
        for (Api888Accounts.Line l : lines) pool.checkBalance(accounts.add(l.name(), l.key()).id);
        pool.changed();
        Map<String, Object> m = list();
        m.put("added", accounts.all().size() - before);
        m.put("read", lines.size());
        return m;
    }

    /** Sửa tài khoản {name?, enabled?, pinned?}; {resume: true} = cho chạy lại tài khoản đang nghỉ (hết tiền / key sai). */
    @PutMapping("/{id}")
    public Map<String, Object> edit(@PathVariable String id, @RequestBody Map<String, Object> body) {
        accounts.update(id, body.get("name") == null ? null : String.valueOf(body.get("name")),
                body.get("enabled") instanceof Boolean b ? b : null, body.get("pinned") instanceof Number n ? n.intValue() : null);
        if (Boolean.TRUE.equals(body.get("resume"))) accounts.setState(id, Api888Accounts.State.OK, null);
        pool.changed();
        return list();
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable String id) {
        accounts.remove(id);
        pool.changed();
        return list();
    }

    /** Tổng số luồng {totalThreads} (0 = tự động theo số tài khoản). */
    @PutMapping("/settings")
    public Map<String, Object> settings(@RequestBody Map<String, Object> body) {
        if (body.get("totalThreads") instanceof Number n) accounts.setTotalThreads(n.intValue());
        pool.changed();
        return list();
    }

    /** Kiểm số dư mọi tài khoản (tài khoản hết tiền đã nạp thì tự chạy lại). */
    @PostMapping("/check")
    public Map<String, Object> checkAll() {
        Map<String, Object> errors = new LinkedHashMap<>();
        for (Api888Accounts.Account a : accounts.all()) {
            Object err = pool.checkBalance(a.id).get("error");
            if (err != null) errors.put(a.name, err);
        }
        Map<String, Object> m = list();
        m.put("errors", errors);
        return m;
    }

    @PostMapping("/{id}/check")
    public Map<String, Object> check(@PathVariable String id) {
        Map<String, Object> r = pool.checkBalance(id);
        Map<String, Object> m = list();
        m.put("error", r.get("error"));
        return m;
    }
}
