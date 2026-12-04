package ark.service.veo;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import ark.dto.VeoAccountDto;
import ark.entity.VeoAccount;
import ark.exception.GlobalExceptionHandler;
import ark.integration.flow.FlowClient;
import ark.integration.flow.FlowErrors;
import ark.integration.flow.FlowException;
import ark.integration.flow.FlowSession;
import ark.repository.VeoAccountRepository;
import lombok.extern.slf4j.Slf4j;

/**
 * Phiên Google Flow của từng tài khoản (bước 2 kế hoạch 2.0): mở phiên từ cookie, nhớ 20 phút, tạo project nếu chưa có,
 * lưu cookie Google làm mới, kiểm tra tài khoản (đăng nhập + credit).
 */
@Slf4j
@Service
public class FlowSessionService {
    private final VeoAccountRepository accounts;
    private final VeoCookieStore cookies;
    private final VeoAccountService accountService;
    private final String flowBaseUrl;
    private final VeoSettings settings;
    private volatile FlowClient flow;
    private volatile String flowProxy;
    private final Map<Long, FlowSession> cache = new ConcurrentHashMap<>();
    private final Map<Long, Object> locks = new ConcurrentHashMap<>();

    public FlowSessionService(VeoAccountRepository accounts, VeoCookieStore cookies, VeoAccountService accountService,
                              @Value("${app.flow-base-url:" + FlowClient.DEFAULT_BASE_URL + "}") String flowBaseUrl, VeoSettings settings) {
        this.accounts = accounts;
        this.cookies = cookies;
        this.accountService = accountService;
        this.flowBaseUrl = flowBaseUrl;
        this.settings = settings;
    }

    /** Client gọi Flow theo proxy hiện tại (đổi proxy trong Cài đặt Veo → tạo client mới, bỏ phiên cũ). */
    public synchronized FlowClient flow() {
        String proxy = settings.proxyRaw();
        if (flow == null || !proxy.equals(flowProxy)) {
            if (flow != null) cache.clear();
            flow = new FlowClient(flowBaseUrl, proxy.isBlank() ? null : proxy);
            flowProxy = proxy;
        }
        return flow;
    }

    /**
     * Phiên dùng được của tài khoản (có project). Mỗi tài khoản chỉ mở một phiên một lúc.
     *
     * @throws FlowException code 401 nếu cookie hết hạn (tài khoản được đánh dấu EXPIRED)
     */
    public FlowSession session(Long accountId) throws Exception {
        FlowSession s = cache.get(accountId);
        if (s != null && !s.expired()) return s;
        synchronized (locks.computeIfAbsent(accountId, k -> new Object())) {
            s = cache.get(accountId);
            if (s != null && !s.expired()) return s;
            VeoAccount a = accountService.account(accountId);
            String cookie = cookies.get(accountId);
            if (cookie == null) throw new FlowException("401", 401, "Tài khoản " + a.getName() + " chưa có cookie – dán cookie ở trang Veo");
            try {
                s = flow().openSession(cookie, a.getUserPrefix(), a.getProjectId());
                if (s.projectId() == null) {
                    s.projectId(flow().createProject(s));
                    log.info("Veo account {}: tạo project Flow {}", a.getName(), s.projectId());
                }
            } catch (FlowException e) {
                if (e.expired()) markExpired(accountId, e.getMessage());
                throw e;
            }
            saveCookie(accountId, cookie, s);
            String project = s.projectId();
            accounts.findById(accountId).ifPresent(x -> {
                if (!Objects.equals(x.getProjectId(), project) || x.getStatus() != VeoAccount.Status.ACTIVE) {
                    x.setProjectId(project);
                    x.setStatus(VeoAccount.Status.ACTIVE);
                    accounts.save(x);
                }
            });
            cache.put(accountId, s);
            return s;
        }
    }

    /** Bỏ phiên đang nhớ (cookie mới / lỗi 401 khi gọi RPC). */
    public void forget(Long accountId) {
        cache.remove(accountId);
    }

    /** Google làm mới cookie qua Set-Cookie → ghi lại để lần sau dùng cookie mới. */
    public void saveCookie(Long accountId, String before, FlowSession s) {
        if (s.cookie() != null && !s.cookie().equals(before)) {
            try {
                cookies.put(accountId, s.cookie());
            } catch (Exception e) {
                log.warn("Không ghi được cookie mới của tài khoản Veo {}: {}", accountId, e.getMessage());
            }
        }
    }

    /** Kiểm tra tài khoản: mở phiên mới (bỏ phiên cũ), đọc credit. Ghi trạng thái / credit / lỗi vào tài khoản. */
    public VeoAccountDto check(Long accountId) {
        forget(accountId);
        VeoAccount a = accountService.account(accountId);
        try {
            FlowSession s = session(accountId);
            String before = s.cookie();
            ark.integration.flow.FlowClient.Credits info = flow().creditInfo(s);
            int credits = info.credits();
            saveCookie(accountId, before, s);
            a = accountService.account(accountId);
            a.setStatus(VeoAccount.Status.ACTIVE);
            a.setCredits(credits);
            a.setCreditsResetAt(info.resetAt());
            a.setLastError(null);
        } catch (FlowException e) {
            a = accountService.account(accountId);
            if (e.expired()) a.setStatus(VeoAccount.Status.EXPIRED);
            FlowErrors.Explanation x = FlowErrors.explain(e);
            // lỗi chưa phân loại: kèm thông báo gốc của Google để biết là gì
            a.setLastError(x.title() + (x.hint().isEmpty() ? " (" + e.getMessage() + ")" : " – " + x.hint()));
            log.warn("Kiểm tra tài khoản Veo {}: {} {}", accountId, e.code(), e.getMessage());
        } catch (Exception e) {
            a = accountService.account(accountId);
            a.setLastError("Không kết nối được Google Flow: " + GlobalExceptionHandler.describe(e));
        }
        a.setLastCheckedAt(Instant.now());
        return accountService.toDto(accounts.save(a));
    }

    /** Gọi RPC bị 401: bỏ phiên, đánh dấu tài khoản hết phiên. */
    public void expired(Long accountId, String why) {
        markExpired(accountId, why);
    }

    private void markExpired(Long accountId, String why) {
        cache.remove(accountId);
        accounts.findById(accountId).ifPresent(x -> {
            x.setStatus(VeoAccount.Status.EXPIRED);
            x.setLastError(why);
            accounts.save(x);
        });
    }
}
