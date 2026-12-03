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

    /** Tạo ảnh và lưu vào target (đuôi .jpg). Lỗi: FlowException (nội dung / tạm thời) hoặc VeoGaveUp (hết tài khoản). */
    public void make(ScriptProject project, String prompt, List<Path> refs, Path target, Consumer<String> say) throws Exception {
        List<VeoAccount> list = pool.candidates(project.getVeoAccounts(), VeoModels.model(VeoModels.DEFAULT_MODEL));
        if (list.isEmpty()) {
            throw new VeoGaveUp("Chưa có tài khoản Google Flow dùng được để tạo ảnh – thêm / kiểm tra tài khoản ở trang Veo", true, null);
        }
        String lastError = null;
        while (true) {
            if (!pool.anyUsable(list)) throw new VeoGaveUp("Hết tài khoản Google Flow dùng được" + (lastError != null ? " – " + lastError : ""), true, null);
            VeoAccount a = pool.acquire(list);
            if (a == null) {
                say.accept("Chờ tài khoản Google Flow rảnh…");
                Thread.sleep(2000);
                continue;
            }
            try {
                String url = flow.generateImage(a.getId(), prompt, project.getVeoImageModel(), project.getRatio(), refs, m -> say.accept(a.getName() + ": " + m));
                say.accept("Đang tải ảnh về…");
                flow.download(url, target);
                return;
            } catch (FlowException e) {
                if (!FlowErrors.isAccount(e.kind())) throw e;
                FlowErrors.Explanation x = FlowErrors.explain(e);
                lastError = a.getName() + ": " + x.title();
                pool.bench(a.getId(), e.kind(), x.title());
                log.info("Ảnh Veo: loại tạm tài khoản {} ({})", a.getName(), x.title());
            } catch (IOException e) {
                throw new FlowException("NETWORK", 0, "Lỗi mạng khi gọi Google Flow: " + GlobalExceptionHandler.describe(e));
            } finally {
                pool.release(a.getId());
            }
        }
    }

    /** Tên model ảnh Flow của dự án (cho thư viện ảnh). */
    public static String modelLabel(ScriptProject p) {
        return "flow-" + FlowImageRequests.model(p.getVeoImageModel()).id();
    }
}
