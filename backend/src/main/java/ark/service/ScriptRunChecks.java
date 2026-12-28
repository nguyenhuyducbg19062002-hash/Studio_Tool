package ark.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ark.config.Config;
import ark.dto.GeneratedFileDto;
import ark.dto.PageResponse;
import ark.dto.ScriptClipDto;
import ark.dto.ScriptClipUpdateRequest;
import ark.dto.ScriptProjectDto;
import ark.dto.ScriptProjectUpdateRequest;
import ark.dto.ScriptRedoRequest;
import ark.dto.ScriptReferenceDto;
import ark.entity.GeneratedFile;
import ark.entity.MediaKind;
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.integration.byteplus.Models;
import ark.integration.byteplus.SavedOutput;
import ark.repository.GeneratedFileRepository;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import lombok.RequiredArgsConstructor;

/**
 * Kiểm tra trước khi chạy dự án: đủ key / tài khoản / model của nguồn video đang chọn.
 * Tách từ ScriptService.java ngày 25/12/2026 (giữ nguyên logic).
 */
@lombok.extern.slf4j.Slf4j
final class ScriptRunChecks {
    private final ScriptService sr;

    ScriptRunChecks(ScriptService sr) {
        this.sr = sr;
    }

    /** Nguồn video của dự án đã sẵn sàng: BytePlus cần API key, BOTSD cần tài khoản đã đăng nhập. */
    void checkCanRun(ScriptProject p) {
        if (p.isVeo()) {
            checkVeo(p);
            if (!p.isVeoFallback()) return;
            // Có Seedance dự phòng: nguồn Seedance chưa sẵn sàng thì vẫn chạy Veo, clip lỗi sẽ chờ ở hàng đợi Seedance
            try {
                checkSeedance(p);
            } catch (RuntimeException e) {
                log.info("Dự án {}: Seedance dự phòng chưa sẵn sàng ({}) – vẫn chạy Veo", p.getId(), e.getMessage());
            }
            return;
        }
        checkSeedance(p);
    }
    /** Có tài khoản Google Flow dùng được cho model Veo của dự án. */
    void checkVeo(ScriptProject p) {
        ark.service.veo.VeoModels.VeoModel m = ark.service.veo.VeoModels.model(p.getVeoModel());
        if (sr.veoPool.candidates(p.getVeoAccounts(), m).isEmpty()) {
            throw new IllegalStateException("Chưa có tài khoản Google Flow " + (m.ultraOnly() ? "Ultra " : "Pro / Ultra ")
                    + "dùng được cho " + m.name() + " – vào trang Veo thêm / kiểm tra tài khoản, hoặc chọn tài khoản trong Cấu hình chạy");
        }
    }
    void checkSeedance(ScriptProject p) {
        if (p.isBotsd()) {
            if (!sr.botsd.configured()) throw new IllegalStateException("Chưa đăng nhập BOTSD – vào Cài đặt › BOTSD đăng nhập trước khi chạy");
            checkBotsd(p);
        } else if (p.isBoyesir()) {
            if (!sr.boyesir.configured()) throw new IllegalStateException("Chưa nhập API key boyesir – vào Cài đặt › boyesir trước khi chạy");
            checkBoyesir(p);
        } else if (p.isMuse()) {
            if (!"16:9".equals(p.getRatio()) && !"9:16".equals(p.getRatio()) && !"1:1".equals(p.getRatio())) {
                throw new IllegalArgumentException("Muse chỉ nên dùng tỉ lệ 16:9, 9:16 hoặc 1:1");
            }
        } else if (p.isOneRoute()) {
            if (!sr.oneroute.videoConfigured()) throw new IllegalStateException("Chưa nhập API key video 1Route – vào Tài khoản Seedance › 1Route trước khi chạy");
            ark.service.oneroute.OneRouteService.VideoModel om = ark.service.oneroute.OneRouteService.videoModel(p.getOnerouteModel());
            if (!om.ratios().contains(p.getRatio())) {
                throw new IllegalArgumentException(om.name() + " (1Route) không hỗ trợ tỉ lệ " + p.getRatio() + " – chọn " + String.join(", ", om.ratios()));
            }
            sr.api888.requireImageHost(); // 1Route nhận link ảnh HTTPS → dùng chung chỗ để ảnh với 888API
        } else if (p.isVipprompt()) {
            if (!sr.vipprompt.configured()) throw new IllegalStateException("Chưa nhập API key Vipprompt – vào Tài khoản Seedance › Vipprompt trước khi chạy");
            ark.service.vipprompt.VippromptCatalog.VideoModel vm = ark.service.vipprompt.VippromptCatalog.video(p.getVippromptModel());
            if (vm == null) {
                throw new IllegalArgumentException("Không thấy model Vipprompt " + p.getVippromptModel() + " trong danh mục vipprompt.cn – chọn model khác");
            }
            if (!vm.ratios().isEmpty() && !vm.ratios().contains(p.getRatio())) {
                throw new IllegalArgumentException(vm.id() + " (Vipprompt) không hỗ trợ tỉ lệ " + p.getRatio() + " – chọn " + String.join(", ", vm.ratios()));
            }
        } else if (p.isApi888()) {
            String why = sr.api888.notReady();
            if (why != null) throw new IllegalStateException(why);
            checkApi888(p);
            sr.api888.requireImageHost(); // TOS chưa bật → báo ngay, không chạy
        } else if (sr.config.apiKey().isEmpty()) {
            throw new IllegalStateException("Chưa có API key – nhập trong trang Cài đặt trước khi chạy");
        }
    }
    /** Ràng buộc của boyesir: tỉ lệ khung app biết. */
    static void checkBoyesir(ScriptProject p) {
        if (!BoyesirService.RATIOS.contains(p.getRatio())) {
            throw new IllegalArgumentException("boyesir: chọn tỉ lệ " + String.join(", ", BoyesirService.RATIOS));
        }
    }
    /** Ràng buộc của model 888API: tỉ lệ khung model nhận. */
    static void checkApi888(ScriptProject p) {
        Api888Service.Model m = Api888Service.model(p.getApi888Model());
        if (!m.ratios().contains(p.getRatio())) {
            throw new IllegalArgumentException(m.name() + " (888API) không hỗ trợ tỉ lệ " + p.getRatio() + " – chọn " + String.join(", ", m.ratios()));
        }
    }
    /** Ràng buộc của BOTSD: tỉ lệ khung, Muse AI chỉ 16:9 / 9:16 và không có chế độ người thật. */
    static void checkBotsd(ScriptProject p) {
        if (!BotsdService.RATIOS.contains(p.getRatio())) {
            throw new IllegalArgumentException("BOTSD không hỗ trợ tỉ lệ " + p.getRatio() + " – chọn " + String.join(", ", BotsdService.RATIOS));
        }
        if ("muse".equals(p.getBotsdModel())) {
            if (!"16:9".equals(p.getRatio()) && !"9:16".equals(p.getRatio())) {
                throw new IllegalArgumentException("Muse AI chỉ hỗ trợ tỉ lệ 16:9 và 9:16");
            }
            if (!"OFF".equals(p.getBotsdRealPerson())) throw new IllegalArgumentException("Muse AI không hỗ trợ chế độ người thật");
        }
    }
}
