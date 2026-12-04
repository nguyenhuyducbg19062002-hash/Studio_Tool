package ark.service.veo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ark.dto.VeoAccountDto;
import ark.dto.VeoAccountRequest;
import ark.entity.VeoAccount;
import ark.integration.byteplus.Json;
import ark.repository.VeoAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Tài khoản Google Flow: thêm / sửa / xoá, dán cookie, nhập từ Vidora Studio. */
@Slf4j
@Service
@RequiredArgsConstructor
public class VeoAccountService {
    private final VeoAccountRepository accounts;
    private final VeoCookieStore cookies;

    public List<VeoAccountDto> list() {
        return accounts.findAllByOrderByNameAsc().stream().map(this::toDto).toList();
    }

    public VeoAccount account(Long id) {
        return accounts.findById(id).orElseThrow(() -> new NoSuchElementException("Không có tài khoản Veo " + id));
    }

    /** Cookie của tài khoản (chỉ dùng trong backend khi gọi Google). */
    public String cookie(Long id) {
        return cookies.get(id);
    }

    @Transactional
    public VeoAccountDto create(VeoAccountRequest req) throws IOException {
        if (req.getName() == null || req.getName().isBlank()) throw new IllegalArgumentException("Chưa nhập tên tài khoản");
        String name = req.getName().trim();
        if (accounts.findByNameIgnoreCase(name).isPresent()) throw new IllegalArgumentException("Đã có tài khoản tên " + name);
        VeoAccount a = new VeoAccount();
        a.setName(name);
        a.setType(req.getType() == null ? VeoAccount.Type.PRO : VeoAccount.Type.valueOf(req.getType()));
        a.setNote(blankToNull(req.getNote()));
        a.setDisabled(Boolean.TRUE.equals(req.getDisabled()) ? true : null);
        String cookie = req.getCookie() == null || req.getCookie().isBlank() ? null : VeoCookieStore.normalize(req.getCookie());
        a.setEmail(blankToNull(req.getEmail()));
        a = accounts.save(a);
        if (cookie != null) cookies.put(a.getId(), cookie);
        if (req.getPassword() != null || req.getTwoFactorSecret() != null) cookies.putLogin(a.getId(), req.getPassword(), req.getTwoFactorSecret());
        return toDto(a);
    }

    @Transactional
    public VeoAccountDto update(Long id, VeoAccountRequest req) throws IOException {
        VeoAccount a = account(id);
        if (req.getName() != null) {
            String name = req.getName().trim();
            if (name.isEmpty()) throw new IllegalArgumentException("Tên tài khoản không được trống");
            accounts.findByNameIgnoreCase(name).filter(o -> !o.getId().equals(id)).ifPresent(o -> {
                throw new IllegalArgumentException("Đã có tài khoản tên " + name);
            });
            a.setName(name);
        }
        if (req.getType() != null) a.setType(VeoAccount.Type.valueOf(req.getType()));
        if (req.getNote() != null) a.setNote(blankToNull(req.getNote()));
        if (req.getDisabled() != null) a.setDisabled(req.getDisabled() ? true : null);
        if (req.getEmail() != null) a.setEmail(blankToNull(req.getEmail()));
        if (req.getPassword() != null || req.getTwoFactorSecret() != null) cookies.putLogin(id, req.getPassword(), req.getTwoFactorSecret());
        if (req.getCookie() != null && !req.getCookie().isBlank()) {
            cookies.put(id, VeoCookieStore.normalize(req.getCookie()));
            // cookie mới → phải kiểm tra lại (bước 2)
            a.setStatus(VeoAccount.Status.UNKNOWN);
            a.setLastError(null);
        }
        return toDto(accounts.save(a));
    }

    @Transactional
    public void delete(Long id) throws IOException {
        VeoAccount a = account(id);
        accounts.delete(a);
        cookies.delete(id);
    }

    /**
     * Nhập tài khoản từ Vidora Studio: đường dẫn tới accounts.json, hoặc thư mục Vidora (tìm data\default_user\accounts.json).
     * Tài khoản trùng tên thì chỉ cập nhật cookie / loại. Trả về {added, updated, skipped, names}.
     */
    @Transactional
    public Map<String, Object> importVidora(String location) throws IOException {
        if (location == null || location.isBlank()) throw new IllegalArgumentException("Chưa nhập đường dẫn");
        Path p = Path.of(location.trim().replaceAll("^\"|\"$", ""));
        if (Files.isDirectory(p)) {
            Path[] tries = { p.resolve("data").resolve("default_user").resolve("accounts.json"),
                    p.resolve("default_user").resolve("accounts.json"), p.resolve("accounts.json") };
            p = null;
            for (Path t : tries) if (Files.isRegularFile(t)) {
                p = t;
                break;
            }
            if (p == null) throw new IllegalArgumentException("Không thấy data\\default_user\\accounts.json trong thư mục " + location);
        }
        if (!Files.isRegularFile(p)) throw new IllegalArgumentException("Không có file " + p);
        Object json;
        try {
            json = Json.parse(Files.readString(p, StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("File " + p.getFileName() + " không phải JSON tài khoản của Vidora");
        }
        if (!(json instanceof Map<?, ?> all)) throw new IllegalArgumentException("File " + p.getFileName() + " không phải JSON tài khoản của Vidora");
        int added = 0, updated = 0;
        List<String> skipped = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Map.Entry<?, ?> e : all.entrySet()) {
            String name = String.valueOf(e.getKey()).trim().replace(",", " ");
            if (name.isEmpty() || name.length() > 80) {
                skipped.add(name);
                continue;
            }
            Object v = e.getValue();
            VeoAccount.Type type = typeOf(Json.str(v, "type"));
            String cookie = Json.str(v, "cookie");
            VeoAccount a = accounts.findByNameIgnoreCase(name).orElse(null);
            boolean isNew = a == null;
            if (isNew) {
                a = new VeoAccount();
                a.setName(name);
            }
            a.setType(type);
            if ("expired".equalsIgnoreCase(Json.str(v, "status"))) a.setStatus(VeoAccount.Status.EXPIRED);
            if (Json.str(v, "email") != null && !Json.str(v, "email").isBlank()) a.setEmail(Json.str(v, "email").trim());
            a = accounts.save(a);
            String pw = Json.str(v, "password"), tf = Json.str(v, "twoFactorSecret");
            if ((pw != null && !pw.isBlank()) || (tf != null && !tf.isBlank())) {
                cookies.putLogin(a.getId(), pw == null || pw.isBlank() ? null : pw, tf == null || tf.isBlank() ? null : tf);
            }
            if (cookie != null && !cookie.isBlank()) {
                try {
                    cookies.put(a.getId(), VeoCookieStore.normalize(cookie));
                } catch (IllegalArgumentException bad) {
                    log.info("Vidora account {}: cookie không đọc được, bỏ qua cookie", name);
                }
            }
            names.add(name);
            if (isNew) added++;
            else updated++;
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("file", p.toString());
        r.put("added", added);
        r.put("updated", updated);
        r.put("skipped", skipped);
        r.put("names", names);
        return r;
    }

    /** Loại tài khoản của Vidora: pro / ultra; normal / khác = FREE. */
    static VeoAccount.Type typeOf(String vidoraType) {
        String t = vidoraType == null ? "" : vidoraType.toLowerCase(Locale.ROOT);
        return t.equals("ultra") ? VeoAccount.Type.ULTRA : t.equals("pro") ? VeoAccount.Type.PRO : VeoAccount.Type.FREE;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Ghi lỗi gần nhất cho tài khoản (không đổi trạng thái). */
    public void note(Long id, String error) {
        accounts.findById(id).ifPresent(a -> {
            a.setLastError(error);
            accounts.save(a);
        });
    }

    public VeoAccountDto toDto(VeoAccount a) {
        return VeoAccountDto.builder().id(a.getId()).name(a.getName()).type(a.getType()).status(a.getStatus())
                .disabled(a.isDisabled()).cookieSet(cookies.has(a.getId())).email(a.getEmail())
                .passwordSet(cookies.login(a.getId()).containsKey("password")).totpSet(cookies.login(a.getId()).containsKey("totp")).projectId(a.getProjectId()).credits(a.getCredits())
                .note(a.getNote()).lastError(a.getLastError()).lastCheckedAt(a.getLastCheckedAt()).createdAt(a.getCreatedAt())
                .cookieUpdatedAt(cookies.updatedAt(a.getId())).creditsResetAt(a.getCreditsResetAt())
                .build();
    }
}
