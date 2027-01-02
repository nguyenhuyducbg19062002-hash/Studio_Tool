package ark.service.veo;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import org.springframework.stereotype.Component;

import ark.entity.ScriptProject;
import ark.entity.VeoAccount;
import ark.exception.GlobalExceptionHandler;
import ark.integration.flow.FlowErrors;
import ark.integration.flow.FlowException;
import ark.integration.flow.FlowImageRequests;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Ảnh tham chiếu của dự án Veo: tạo bằng Banana trên Google Flow (cùng tài khoản Google của dự án), không dùng BytePlus.
 * Chọn tài khoản rảnh; tài khoản hết phiên / hết credit / hết lượt bị loại tạm và ảnh chuyển sang tài khoản khác.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VeoImageMaker {
    private final VeoAccountPool pool;
    private final FlowVideoService flow;

    /** Số tài khoản Google dự án dùng để tạo ảnh (để giới hạn số ảnh gửi cùng lúc); ít nhất 1. */
    public int accountCount(ScriptProject project) {
        return Math.max(1, pool.candidates(project.getVeoAccounts(), VeoModels.model(VeoModels.DEFAULT_MODEL)).size());
    }

    /** Số ảnh tạo cùng lúc tối đa trên một tài khoản Google (cài đặt trang Veo). */
    public int imagesPerAccount() {
        return pool.perAccount(VeoAccountPool.Kind.IMAGE);
    }


    /** Tạo ảnh và lưu vào target (đuôi .jpg). Lỗi: FlowException (nội dung / tạm thời) hoặc VeoGaveUp (hết tài khoản). */
    public void make(ScriptProject project, String prompt, List<Path> refs, Path target, Consumer<String> say, FlowVideoService.ImageScope scope,
                     ark.service.ImageJobMemo memo) throws Exception {
        String fp = ark.service.ImageJobMemo.fingerprint("flow:" + project.getVeoImageModel(), prompt, project.getRatio(), refs);
        String made = memo.payload("flow-url", fp);
        if (made != null) {
            say.accept("Ảnh đã tạo từ lần trước – chỉ tải về, không tạo lại…");
            memo.forget(); // tải vẫn hỏng (link hết hạn) thì "Tạo lại" là tạo mới
            int bar = made.indexOf('|');
            download(made.substring(bar + 1), target, Long.valueOf(made.substring(0, bar)), say);
            return;
        }
        List<VeoAccount> list = pool.candidates(project.getVeoAccounts(), VeoModels.model(VeoModels.DEFAULT_MODEL));
        if (list.isEmpty()) {
            throw new VeoGaveUp("Chưa có tài khoản Google Flow dùng được để tạo ảnh – thêm / kiểm tra tài khoản ở trang Veo", true, null);
        }
        String lastError = null;
        int busy = 0;
        while (true) {
            if (!pool.anyUsable(list)) throw new VeoGaveUp("Hết tài khoản Google Flow dùng được" + (lastError != null ? " – " + lastError : ""), true, null);
            VeoAccount a = pool.acquire(list, VeoAccountPool.Kind.IMAGE);
            if (a == null) {
                say.accept("Chờ tài khoản Google Flow rảnh…");
                Thread.sleep(2000);
                continue;
            }
            try {
                String url = flow.generateImage(a.getId(), prompt, project.getVeoImageModel(), project.getRatio(), refs, m -> say.accept(a.getName() + ": " + m), scope);
                memo.remember("flow-url", fp, a.getId() + "|" + url);
                download(url, target, a.getId(), say); // ảnh đã tạo (đã tốn credit) → chỉ tải lại, không tạo lại
                memo.forget();
                return;
            } catch (FlowException e) {
                // Google chặn tạm tài khoản này (gửi dồn dập, chưa tạo ảnh): còn tài khoản khác không bị chặn → đổi sang gửi ngay
                // (tối đa số tài khoản lần); không còn thì để ScriptImageRunner cho cả dự án nghỉ như cũ
                if (e.kind() == FlowErrors.Kind.BUSY && busy++ < list.size() && pool.anyFresh(list, a.getId())) {
                    say.accept(a.getName() + ": Google chặn tạm vì gửi dồn dập – đổi sang tài khoản khác gửi ngay");
                    log.info("Ảnh Veo: tài khoản {} bị chặn tạm ({}) – đổi tài khoản", a.getName(), e.code());
                    continue;
                }
                if (!FlowErrors.isAccount(e.kind())) throw e;
                FlowErrors.Explanation x = FlowErrors.explain(e);
                lastError = a.getName() + ": " + x.title();
                pool.bench(a.getId(), e.kind(), x.title());
                log.info("Ảnh Veo: loại tạm tài khoản {} ({})", a.getName(), x.title());
            } catch (IOException e) {
                if (ark.service.access.SubmitUncertain.notSent(e)) throw e;
                throw new FlowException("NETWORK", 0, "Lỗi mạng khi gọi Google Flow: " + GlobalExceptionHandler.describe(e));
            } finally {
                pool.release(a.getId(), VeoAccountPool.Kind.IMAGE);
            }
        }
    }

    private void download(String url, Path target, Long accountId, Consumer<String> say) throws InterruptedException {
        String last = null;
        for (int i = 1; i <= 4; i++) {
            say.accept(i == 1 ? "Đang tải ảnh về…" : "Tải ảnh lỗi (" + last + ") – thử lại lần " + i + "/4…");
            try {
                flow.download(url, target, accountId);
                return;
            } catch (IOException e) {
                last = e.getMessage();
                Thread.sleep(3000L * i);
            }
        }
        // không ném lỗi "tạm thời": tạo lại sẽ tốn thêm credit
        throw new FlowException("DOWNLOAD_FAILED", 0, "Google Flow đã tạo ảnh nhưng không tải về được (" + last
                + ") – bấm “Tạo lại” để tải lần nữa (không tạo lại ảnh)");
    }

    /** Tên model ảnh Flow của dự án (cho thư viện ảnh). */
    public static String modelLabel(ScriptProject p) {
        return "flow-" + FlowImageRequests.model(p.getVeoImageModel()).id();
    }
}
