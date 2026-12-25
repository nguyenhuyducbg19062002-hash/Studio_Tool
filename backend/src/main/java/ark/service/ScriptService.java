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

/** Nghiệp vụ dự án kịch bản: cấu hình, ảnh tham chiếu, chạy / tạm dừng, làm lại clip. Việc gửi clip do {@link ScriptRunner} làm. */
@Service
@RequiredArgsConstructor
public class ScriptService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ScriptService.class);
    private static final Pattern STT_QUERY = Pattern.compile("^#?(\\d{1,4})(?:[-–]#?(\\d{1,4}))?$");

    /**
     * Ô tìm là danh sách chọn clip khi mọi mục (ngăn bằng dấu phẩy / chấm phẩy / khoảng trắng) đều là STT ("12", "#12"),
     * khoảng STT ("10-15") hoặc đúng mã một clip ("EP01-S1-A") → lọc đúng các clip đó. Không thì null (tìm chữ như cũ).
     */
    static java.util.function.Predicate<ScriptClip> pickList(String query, List<ScriptClip> all) {
        if (query == null || query.isBlank()) return null;
        String norm = query.trim().replaceAll("\\s*[-–]\\s*", "-").replaceAll("#\\s+", "#");
        List<int[]> ranges = new ArrayList<>();
        Set<String> codes = new java.util.HashSet<>();
        Set<String> known = new java.util.HashSet<>();
        for (ScriptClip c : all) known.add(c.getCode().toLowerCase(Locale.ROOT));
        for (String tok : norm.split("[,;\\s]+")) {
            String t = tok.trim().toLowerCase(Locale.ROOT);
            if (t.isEmpty()) continue;
            Matcher m = STT_QUERY.matcher(t);
            if (m.matches()) {
                int a = Integer.parseInt(m.group(1)), b = m.group(2) == null ? a : Integer.parseInt(m.group(2));
                ranges.add(new int[] {Math.min(a, b), Math.max(a, b)});
            } else if (known.contains(t)) {
                codes.add(t);
            } else {
                return null; // có mục không phải STT / mã → tìm chữ
            }
        }
        if (ranges.isEmpty() && codes.isEmpty()) return null;
        return c -> codes.contains(c.getCode().toLowerCase(Locale.ROOT))
                || ranges.stream().anyMatch(r -> c.getSeq() >= r[0] && c.getSeq() <= r[1]);
    }
    private static final Pattern RANGE =Pattern.compile("^(\\d+)\\s*[-–]\\s*(\\d+)$");
    private static final Set<String> IMAGE_EXT = Set.of("jpg", "jpeg", "png", "webp", "bmp");

    private final Config config;
    private final ScriptProjectRepository projects;
    private final ScriptClipRepository clips;
    private final ScriptReferenceRepository references;
    private final GeneratedFileRepository files;
    private final FileLibraryService fileLibrary;
    private final ScriptRunner runner;
    private final ScriptImageRunner imageRunner;
    private final AssetLibraryService assetLibrary;
    private final ScriptPromptWriter promptWriter;
    private final ScriptBlockAnalyzer blockAnalyzer;
    private final BotsdService botsd;
    private final Api888Service api888;
    private final BoyesirService boyesir;
    private final ark.service.oneroute.OneRouteService oneroute;
    private final ark.service.veo.VeoAccountPool veoPool;

    // ---------- dự án ----------

    public List<ScriptProjectDto> list() {
        return projects.findAllByOrderByCreatedAtDesc().stream().map(this::toDto).toList();
    }

    public ScriptProjectDto get(Long id) {
        return toDto(project(id));
    }

    public ScriptProject project(Long id) {
        return projects.findById(id).orElseThrow(() -> new NoSuchElementException("Không có dự án kịch bản " + id));
    }

    @Transactional
    public ScriptProjectDto update(Long id, ScriptProjectUpdateRequest req) {
        ScriptProject p = project(id);
        if (req.getName() != null) p.setName(req.getName().trim());
        Models.VideoModel m = Models.video(req.getModel() != null ? req.getModel() : p.getModel());
        if (!m.omni()) throw new IllegalArgumentException(m.name() + " không hỗ trợ ảnh tham chiếu – chọn Seedance 2.x");
        p.setModel(m.id());
        String res = req.getResolution() != null ? req.getResolution() : p.getResolution();
        if (!m.resolutions().contains(res)) {
            if (req.getResolution() != null) throw new IllegalArgumentException(m.name() + " không hỗ trợ độ phân giải " + res);
            res = m.defaultResolution();
        }
        p.setResolution(res);
        if (req.getRatio() != null) p.setRatio(req.getRatio());
        if (req.getGenerateAudio() != null) p.setGenerateAudio(req.getGenerateAudio());
        if (req.getMaxParallel() != null) p.setMaxParallel(req.getMaxParallel());
        if (req.getImageParallel() != null) p.setImageParallel(req.getImageParallel());
        if (req.getProvider() != null) p.setProvider(req.getProvider());
        if (req.getBotsdModel() != null) p.setBotsdModel(req.getBotsdModel());
        if (req.getBotsdResolution() != null) p.setBotsdResolution(req.getBotsdResolution());
        if (req.getBotsdRealPerson() != null) p.setBotsdRealPerson(req.getBotsdRealPerson());
        if (req.getApi888Model() != null) p.setApi888Model(req.getApi888Model().trim());
        if (req.getBoyesirModel() != null) p.setBoyesirModel(req.getBoyesirModel().trim());
        if (req.getOnerouteModel() != null) p.setOnerouteModel(req.getOnerouteModel().trim());
        if (req.getBoyesirResolution() != null) p.setBoyesirResolution(req.getBoyesirResolution().isBlank() ? null : req.getBoyesirResolution());
        if (req.getEngine() != null) p.setEngine(req.getEngine());
        if (req.getVeoModel() != null) p.setVeoModel(req.getVeoModel());
        if (req.getVeoAccounts() != null) {
            String a = req.getVeoAccounts().trim();
            p.setVeoAccounts(a.isEmpty() ? null : a);
        }
        if (req.getVeoFallback() != null) {
            boolean turnedOff = p.isVeoFallback() && !req.getVeoFallback();
            p.setVeoFallback(req.getVeoFallback());
            if (turnedOff || !req.getVeoFallback()) {
                // tắt chuyển Seedance: clip đã chuyển mà chưa chạy xong thì quay lại chạy Veo
                for (ScriptClip c : clips.findByProjectIdOrderBySeq(id)) {
                    if ("SEEDANCE".equals(c.getEngine()) && c.getStatus() != ScriptClip.Status.SUCCEEDED
                            && c.getStatus() != ScriptClip.Status.GENERATING) {
                        c.setEngine(null);
                        c.setFallbackReason(null);
                        c.setTaskId(null);
                        c.setAttempt(0);
                        c.setError(null);
                        clips.save(c);
                    }
                }
            }
        }
        if (req.getVeoImageModel() != null) p.setVeoImageModel(req.getVeoImageModel());
        if (req.getRefFolder() != null) p.setRefFolder(req.getRefFolder().isBlank() ? null : req.getRefFolder().trim());
        if (req.getVideoFolder() != null) p.setVideoFolder(req.getVideoFolder().isBlank() ? null : req.getVideoFolder().trim());
        if (p.isFolderProject()) {
            for (String f : new String[] {p.getRefFolder(), p.getVideoFolder()}) {
                if (f != null && !Files.isDirectory(Path.of(p.getRootDir()).resolve(f))) {
                    throw new IllegalArgumentException("Không có thư mục \"" + f + "\" trong dự án");
                }
            }
        }
        // Seedance là nguồn chính, hoặc nguồn dự phòng khi Veo lỗi → kiểm tra ràng buộc của nguồn Seedance
        if (!p.isVeo() || p.isVeoFallback()) {
            if (p.isBotsd()) checkBotsd(p);
            if (p.isApi888()) checkApi888(p);
            if (p.isBoyesir()) checkBoyesir(p);
        }
        if (req.getMaxAttempts() != null) p.setMaxAttempts(req.getMaxAttempts());
        if (req.getAutoApproveImages() != null) p.setAutoApproveImages(req.getAutoApproveImages());
        if (req.getRefSaveDir() != null) {
            String d = req.getRefSaveDir().trim();
            if (!d.isEmpty() && !Path.of(d).isAbsolute()) throw new IllegalArgumentException("Thư mục lưu ảnh phải là đường dẫn đầy đủ, vd D:\\Anh REF");
            p.setRefSaveDir(d.isEmpty() ? null : d);
        }
        if (req.getRefSaveMode() != null) p.setRefSaveMode(req.getRefSaveMode());
        if ("FOLDER".equals(p.getRefSaveMode()) && p.getRefSaveDir() == null) {
            throw new IllegalArgumentException("Chọn “Thư mục riêng” thì phải nhập đường dẫn thư mục");
        }
        if (req.getImageModel() != null) {
            String im0 = req.getImageModel();
            if (Api888Service.isImageModel(im0)) {
                if (Api888Service.imageModel(im0) == null) throw new IllegalArgumentException("Model ảnh 888API không rõ: " + im0);
                p.setImageModel(im0);
            } else if (ark.service.oneroute.OneRouteService.isImageModel(im0)) {
                if (ark.service.oneroute.OneRouteService.imageModel(im0) == null) throw new IllegalArgumentException("Model ảnh 1Route không rõ: " + im0);
                p.setImageModel(im0);
            } else p.setImageModel(Models.image(im0).id());
        }
        if (req.getPromptModel() != null) p.setPromptModel(Models.text(req.getPromptModel()).id());
        Models.ImageModel im = ScriptImageRunner.model(p);
        String size = req.getImageSize() != null ? req.getImageSize() : p.getImageSize();
        if (size == null || !im.sizes().contains(size)) {
            if (req.getImageSize() != null) throw new IllegalArgumentException(im.name() + " không hỗ trợ kích thước " + size);
            size = im.defaultSize();
        }
        p.setImageSize(size);
        ScriptProject saved = projects.save(p);
        ProjectArkDir.saveQuietly(saved); // dự án theo thư mục: giữ cài đặt trong <dự án>/.ark/project.json
        return toDto(saved);
    }

    @Transactional
    public void delete(Long id) {
        delete(id, false);
    }

    /**
     * Xoá dự án. deleteImages = true → xoá luôn ảnh tham chiếu của dự án (file + thư viện; video giữ lại);
     * false → ảnh / video ở lại thư viện thành "không thuộc dự án nào".
     */
    public void delete(Long id, boolean deleteImages) {
        ScriptProject p = project(id);
        if (p.getStatus() == ScriptProject.Status.RUNNING || clips.countByProjectIdAndStatus(id, ScriptClip.Status.GENERATING) > 0) {
            throw new IllegalStateException("Dự án đang chạy – tạm dừng và chờ các clip đang tạo xong rồi mới xoá");
        }
        clips.deleteByProjectId(id);
        references.deleteByProjectId(id);
        for (GeneratedFile f : fileLibrary.filesOf(id)) {
            try {
                if (deleteImages && f.getKind() == MediaKind.IMAGE) {
                    fileLibrary.delete(f.getId());
                } else {
                    f.setProjectId(null);
                    fileLibrary.save(f);
                }
            } catch (Exception e) {
                log.warn("Không xoá / tách được file {} của dự án {}: {}", f.getName(), id, e.getMessage());
            }
        }
        projects.delete(p);
    }

    /** Tiếp tục lượt “chỉ chạy clip đã chọn” đang tạm dừng (không kéo theo cả kịch bản). */
    @Transactional
    public ScriptProjectDto resumeSelected(Long id) {
        ScriptProject p = project(id);
        checkCanRun(p);
        if (!p.isOnlySelected()) throw new IllegalStateException("Dự án không có lượt chạy clip đã chọn nào đang dở");
        p.setStatus(ScriptProject.Status.RUNNING);
        p.setPausedReason(null);
        p.setCooldownUntil(null);
        return toDto(projects.save(p));
    }

    /** Chạy cả kịch bản (nút “Chạy video”): mọi clip đang chờ, bỏ chế độ chỉ chạy clip đã chọn. */
    @Transactional
    public ScriptProjectDto start(Long id) {
        checkCanRun(project(id));
        clips.clearRunSelected(id);
        ScriptProject p = project(id);
        p.setOnlySelected(false);
        p.setStatus(ScriptProject.Status.RUNNING);
        p.setPausedReason(null);
        p.setCooldownUntil(null);
        return toDto(projects.save(p));
    }

    /** Nguồn video của dự án đã sẵn sàng: BytePlus cần API key, BOTSD cần tài khoản đã đăng nhập. */
    private void checkCanRun(ScriptProject p) {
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
    private void checkVeo(ScriptProject p) {
        ark.service.veo.VeoModels.VeoModel m = ark.service.veo.VeoModels.model(p.getVeoModel());
        if (veoPool.candidates(p.getVeoAccounts(), m).isEmpty()) {
            throw new IllegalStateException("Chưa có tài khoản Google Flow " + (m.ultraOnly() ? "Ultra " : "Pro / Ultra ")
                    + "dùng được cho " + m.name() + " – vào trang Veo thêm / kiểm tra tài khoản, hoặc chọn tài khoản trong Cấu hình chạy");
        }
    }

    private void checkSeedance(ScriptProject p) {
        if (p.isBotsd()) {
            if (!botsd.configured()) throw new IllegalStateException("Chưa đăng nhập BOTSD – vào Cài đặt › BOTSD đăng nhập trước khi chạy");
            checkBotsd(p);
        } else if (p.isBoyesir()) {
            if (!boyesir.configured()) throw new IllegalStateException("Chưa nhập API key boyesir – vào Cài đặt › boyesir trước khi chạy");
            checkBoyesir(p);
        } else if (p.isMuse()) {
            if (!"16:9".equals(p.getRatio()) && !"9:16".equals(p.getRatio()) && !"1:1".equals(p.getRatio())) {
                throw new IllegalArgumentException("Muse chỉ nên dùng tỉ lệ 16:9, 9:16 hoặc 1:1");
            }
        } else if (p.isOneRoute()) {
            if (!oneroute.videoConfigured()) throw new IllegalStateException("Chưa nhập API key video 1Route – vào Tài khoản Seedance › 1Route trước khi chạy");
            ark.service.oneroute.OneRouteService.VideoModel om = ark.service.oneroute.OneRouteService.videoModel(p.getOnerouteModel());
            if (!om.ratios().contains(p.getRatio())) {
                throw new IllegalArgumentException(om.name() + " (1Route) không hỗ trợ tỉ lệ " + p.getRatio() + " – chọn " + String.join(", ", om.ratios()));
            }
            api888.requireImageHost(); // 1Route nhận link ảnh HTTPS → dùng chung chỗ để ảnh với 888API
        } else if (p.isApi888()) {
            String why = api888.notReady();
            if (why != null) throw new IllegalStateException(why);
            checkApi888(p);
            api888.requireImageHost(); // TOS chưa bật → báo ngay, không chạy
        } else if (config.apiKey().isEmpty()) {
            throw new IllegalStateException("Chưa có API key – nhập trong trang Cài đặt trước khi chạy");
        }
    }

    /** Ràng buộc của boyesir: tỉ lệ khung app biết. */
    private static void checkBoyesir(ScriptProject p) {
        if (!BoyesirService.RATIOS.contains(p.getRatio())) {
            throw new IllegalArgumentException("boyesir: chọn tỉ lệ " + String.join(", ", BoyesirService.RATIOS));
        }
    }

    /** Ràng buộc của model 888API: tỉ lệ khung model nhận. */
    private static void checkApi888(ScriptProject p) {
        Api888Service.Model m = Api888Service.model(p.getApi888Model());
        if (!m.ratios().contains(p.getRatio())) {
            throw new IllegalArgumentException(m.name() + " (888API) không hỗ trợ tỉ lệ " + p.getRatio() + " – chọn " + String.join(", ", m.ratios()));
        }
    }

    /** Ràng buộc của BOTSD: tỉ lệ khung, Muse AI chỉ 16:9 / 9:16 và không có chế độ người thật. */
    private static void checkBotsd(ScriptProject p) {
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

    @Transactional
    public ScriptProjectDto pause(Long id) {
        ScriptProject p = project(id);
        p.setStatus(ScriptProject.Status.PAUSED);
        long gen = clips.countByProjectIdAndStatus(id, ScriptClip.Status.GENERATING);
        p.setPausedReason("Đã tạm dừng" + (gen > 0 ? " – " + gen + " clip đang tạo vẫn chạy tiếp cho xong" : ""));
        return toDto(projects.save(p));
    }

    /** Chạy lại chỉ các clip lỗi / đã huỷ (không kéo theo clip chờ khác). */
    @Transactional
    public ScriptProjectDto retryFailed(Long id) {
        List<Long> ids = clips.findByProjectIdOrderBySeq(id).stream()
                .filter(c -> c.getStatus() == ScriptClip.Status.FAILED || c.getStatus() == ScriptClip.Status.CANCELLED)
                .map(ScriptClip::getId).toList();
        if (ids.isEmpty()) throw new IllegalStateException("Không có clip lỗi / đã huỷ");
        return startSelected(id, ids, c -> resetForRun(c, 0));
    }

    /**
     * Chạy chỉ các clip được chọn (theo id và / hoặc theo cảnh). Clip đang tạo bỏ qua; clip đã xong chỉ tạo lại khi redoDone;
     * clip đang chờ giữ nguyên (kể cả task đang theo dõi), clip lỗi / đã huỷ được đặt lại.
     */
    @Transactional
    public ScriptProjectDto runClips(Long id, ark.dto.ScriptRunClipsRequest req) {
        project(id);
        Set<Long> wantIds = req.getClipIds() == null ? Set.of() : Set.copyOf(req.getClipIds());
        Set<String> wantScenes = req.getScenes() == null ? Set.of() : Set.copyOf(req.getScenes());
        if (wantIds.isEmpty() && wantScenes.isEmpty()) throw new IllegalArgumentException("Chưa chọn clip hoặc cảnh nào");
        List<ScriptClip> hit = clips.findByProjectIdOrderBySeq(id).stream()
                .filter(c -> wantIds.contains(c.getId()) || wantScenes.contains(sceneOf(c))).toList();
        List<Long> ids = hit.stream().filter(c -> c.getStatus() != ScriptClip.Status.GENERATING)
                .filter(c -> req.isRedoDone() || c.getStatus() != ScriptClip.Status.SUCCEEDED)
                .map(ScriptClip::getId).toList();
        if (ids.isEmpty()) {
            throw new IllegalStateException("Các clip đã chọn đều đã xong hoặc đang tạo – tick “Tạo lại cả clip đã xong” nếu muốn tạo lại");
        }
        int prio = clips.maxPriority(id) + 1;
        return startSelected(id, ids, c -> {
            if (c.getStatus() == ScriptClip.Status.PENDING) c.setRunPriority(prio);
            else resetForRun(c, prio);
        });
    }

    /** Danh sách cảnh (theo cột cảnh trong Excel, giữ thứ tự kịch bản) kèm số clip theo trạng thái – để chọn chạy theo cảnh. */
    public List<Map<String, Object>> scenes(Long id) {
        project(id);
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        for (ScriptClip c : clips.findByProjectIdOrderBySeq(id)) {
            Map<String, Object> s = out.computeIfAbsent(sceneOf(c), k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("scene", k);
                m.put("total", 0);
                m.put("done", 0);
                m.put("failed", 0);
                m.put("firstCode", c.getCode());
                return m;
            });
            s.merge("total", 1, (a, b) -> (Integer) a + (Integer) b);
            if (c.getStatus() == ScriptClip.Status.SUCCEEDED) s.merge("done", 1, (a, b) -> (Integer) a + (Integer) b);
            if (c.getStatus() == ScriptClip.Status.FAILED) s.merge("failed", 1, (a, b) -> (Integer) a + (Integer) b);
        }
        return new ArrayList<>(out.values());
    }

    private static String sceneOf(ScriptClip c) {
        return c.getSceneTitle() == null || c.getSceneTitle().isBlank() ? "(Không có tên cảnh)" : c.getSceneTitle().trim();
    }

    /**
     * Đưa các clip vào lượt chạy mà KHÔNG kéo theo cả kịch bản: dự án đang chạy cả kịch bản thì chỉ cần đưa clip vào hàng đợi;
     * nếu không, dự án chuyển sang “chỉ chạy clip đã chọn” (đang chạy chế độ này thì thêm clip vào lượt hiện tại).
     */
    private ScriptProjectDto startSelected(Long id, List<Long> clipIds, java.util.function.Consumer<ScriptClip> prepare) {
        ScriptProject before = project(id);
        checkCanRun(before);
        boolean running = before.getStatus() == ScriptProject.Status.RUNNING;
        boolean runningAll = running && !before.isOnlySelected();
        // Lượt chọn mới (đang tạm dừng giữa một lượt chọn thì thêm vào lượt đó, không bỏ lựa chọn cũ)
        if (!running && !before.isOnlySelected()) clips.clearRunSelected(id); // – chạy trước khi sửa clip (lệnh này xoá bộ nhớ đệm JPA)
        for (ScriptClip c : clips.findAllById(clipIds)) {
            prepare.accept(c);
            if (!runningAll) c.setRunSelected(true);
            clips.save(c);
        }
        ScriptProject p = project(id);
        if (!runningAll) {
            p.setOnlySelected(true);
            p.setStatus(ScriptProject.Status.RUNNING);
            p.setPausedReason(null);
            p.setCooldownUntil(null);
            p = projects.save(p);
        }
        return toDto(p);
    }

    /** Làm lại clip theo mã ("005, 012-015, 019A"), có thể kèm ghi chú đạo diễn ghép vào cuối prompt. */
    @Transactional
    public ScriptProjectDto redo(Long id, ScriptRedoRequest req) {
        List<ScriptClip> all = clips.findByProjectIdOrderBySeq(id);
        Set<ScriptClip> picked = new LinkedHashSet<>();
        List<String> unknown = new ArrayList<>();
        for (String tok : req.getCodes().replaceAll("\\s*[-–]\\s*", "-").split("[,;\\s]+")) {
            String t = tok.trim();
            if (t.isEmpty()) continue;
            Matcher m = RANGE.matcher(t);
            if (m.matches()) {
                int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
                List<ScriptClip> hit = all.stream().filter(c -> {
                    Integer n = numberOf(c.getCode());
                    return n != null && n >= Math.min(a, b) && n <= Math.max(a, b);
                }).toList();
                if (hit.isEmpty()) unknown.add(t);
                picked.addAll(hit);
            } else {
                List<ScriptClip> hit = all.stream().filter(c -> c.getCode().equalsIgnoreCase(t)
                        || (t.matches("\\d+") && Integer.valueOf(Integer.parseInt(t)).equals(numberOfExact(c.getCode())))).toList();
                if (hit.isEmpty()) unknown.add(t);
                picked.addAll(hit);
            }
        }
        if (!unknown.isEmpty()) throw new IllegalArgumentException("Không có clip: " + String.join(", ", unknown));
        if (picked.isEmpty()) throw new IllegalArgumentException("Chưa nhập mã clip");
        List<String> busy = picked.stream().filter(c -> c.getStatus() == ScriptClip.Status.GENERATING).map(ScriptClip::getCode).toList();
        if (!busy.isEmpty()) throw new IllegalStateException("Clip đang tạo, dừng trước khi làm lại: " + String.join(", ", busy));
        int prio = clips.maxPriority(id) + 1;
        String note = req.getNote() == null ? "" : req.getNote().trim();
        // Chỉ chạy các clip làm lại, không kéo theo cả kịch bản
        return startSelected(id, picked.stream().map(ScriptClip::getId).toList(), c -> {
            if (!note.isEmpty()) {
                c.setPrompt(c.getPrompt() + "\n\nREVISION NOTE FROM THE DIRECTOR (apply this change, keep everything else unchanged): " + note);
                c.setPromptEdited(true);
            }
            resetForRun(c, prio);
        });
    }

    // ---------- clip ----------

    public List<Map<String, Object>> clipSpecs(Long id) {
        project(id);
        List<Map<String, Object>> out = new ArrayList<>();
        for (ScriptClip c : clips.findByProjectIdOrderBySeq(id)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("code", c.getCode());
            m.put("duration", c.getDuration());
            m.put("images", c.refList().size());
            m.put("promptLen", c.getPrompt() == null ? 0 : c.getPrompt().length());
            m.put("status", c.getStatus().name());
            m.put("dataWarnings", c.warningList().size());
            out.add(m);
        }
        return out;
    }

    /** Giới hạn của model đang chọn trên màn hình (null = không kiểm): số ảnh, số giây tối đa nhận được, số ký tự prompt. */
    public record Limits(Integer images, Integer seconds, Integer prompt) {
        boolean exceeds(ScriptClip c) {
            if (c.getStatus() == ScriptClip.Status.SUCCEEDED) return false;
            return (images != null && c.refList().size() > images) || (seconds != null && c.getDuration() > seconds)
                    || (prompt != null && c.getPrompt() != null && c.getPrompt().length() > prompt);
        }
    }

    public PageResponse<ScriptClipDto> clips(Long id, String status, String q, int page, int size) {
        return clips(id, status, q, page, size, null);
    }

    public PageResponse<ScriptClipDto> clips(Long id, String status, String q, int page, int size, Limits lim) {
        Map<String, ScriptReference> refs = refMap(id);
        ScriptRunner.RefCheck check = runner.refCheck(refs);
        List<ScriptClip> all = clips.findByProjectIdOrderBySeq(id);
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        // Tìm theo danh sách STT / mã clip: "12", "#12", "10-15", "2,3,4,6,112,222", "2, 10-15, EP01-S1-A"
        java.util.function.Predicate<ScriptClip> pick = pickList(query, all);
        List<ScriptClip> filtered = all.stream().filter(c -> {
            if (status != null && !status.isBlank()) {
                switch (status.toUpperCase(Locale.ROOT)) {
                    case "BLOCKED" -> {
                        if (c.getStatus() != ScriptClip.Status.PENDING || check.missing(c).isEmpty()) return false;
                    }
                    case "READY" -> { // Sẵn sàng: chờ chạy và đủ ảnh
                        if (c.getStatus() != ScriptClip.Status.PENDING || !check.missing(c).isEmpty()) return false;
                    }
                    case "WARNING" -> { // lỗi dữ liệu, hoặc vượt giới hạn của model đang chọn (màn hình gửi kèm)
                        if (c.warningList().isEmpty() && !(lim != null && lim.exceeds(c))) return false;
                    }
                    default -> {
                        if (!c.getStatus().name().equalsIgnoreCase(status)) return false;
                    }
                }
            }
            if (query.isEmpty()) return true;
            if (pick != null) return pick.test(c);
            return c.getCode().toLowerCase(Locale.ROOT).contains(query)
                    || (c.getSceneTitle() != null && c.getSceneTitle().toLowerCase(Locale.ROOT).contains(query))
                    || (c.getRefCodes() != null && c.getRefCodes().toLowerCase(Locale.ROOT).contains(query))
                    || c.getPrompt().toLowerCase(Locale.ROOT).contains(query);
        }).toList();
        int from = Math.min((Math.max(page, 1) - 1) * size, filtered.size());
        int to = Math.min(from + size, filtered.size());
        List<ScriptClipDto> items = filtered.subList(from, to).stream().map(c -> toDto(c, check)).toList();
        return new PageResponse<>(items, filtered.size(), page, size);
    }

    public ScriptClip clip(Long clipId) {
        return clips.findById(clipId).orElseThrow(() -> new NoSuchElementException("Không có clip " + clipId));
    }

    @Transactional
    public ScriptClipDto updateClip(Long clipId, ScriptClipUpdateRequest req) {
        ScriptClip c = clip(clipId);
        if (c.getStatus() == ScriptClip.Status.GENERATING) throw new IllegalStateException("Clip đang tạo – dừng trước khi sửa");
        String prompt = req.getPrompt().trim();
        if (!prompt.equals(c.getPrompt())) {
            c.setPrompt(prompt);
            c.setPromptEdited(true);
        }
        if (Boolean.TRUE.equals(req.getUseExcelPrompt()) && c.getExcelPrompt() != null) { // lấy lại prompt Excel, bỏ đánh dấu sửa tay
            c.setPrompt(c.getExcelPrompt());
            c.setPromptEdited(false);
        }
        if (!c.isPromptEdited() || prompt.equals(c.getExcelPrompt())) c.setExcelPrompt(null);
        if (req.getDuration() != null) c.setDuration(req.getDuration());
        if (req.getRefCodes() != null) ClipRefEdit.apply(c, req.getRefCodes(), references);
        clips.saveAndFlush(c);
        if (req.isRun()) { // chỉ chạy clip này
            int prio = clips.maxPriority(c.getProjectId()) + 1;
            startSelected(c.getProjectId(), List.of(clipId), x -> resetForRun(x, prio));
        }
        return toDto(clip(clipId), runner.refCheck(refMap(c.getProjectId())));
    }

    @Transactional
    public ScriptClipDto runClip(Long clipId) {
        ScriptClip c = clip(clipId);
        if (c.getStatus() == ScriptClip.Status.GENERATING) throw new IllegalStateException("Clip đang tạo");
        int prio = clips.maxPriority(c.getProjectId()) + 1;
        // Chỉ chạy clip này (clip đang chờ giữ task đang theo dõi, clip khác thì tạo lại)
        startSelected(c.getProjectId(), List.of(clipId), x -> {
            if (x.getStatus() == ScriptClip.Status.PENDING) x.setRunPriority(prio);
            else resetForRun(x, prio);
        });
        return toDto(clip(clipId), runner.refCheck(refMap(c.getProjectId())));
    }

    @Transactional
    public ScriptClipDto cancelClip(Long clipId) {
        ScriptClip c = clip(clipId);
        if (!runner.requestCancel(clipId) && clips.cancelPending(clipId, "Đã huỷ", Instant.now()) == 0) {
            // Không đang chạy cũng không còn PENDING: có thể vừa được bộ chạy nhận → yêu cầu dừng lần nữa
            runner.requestCancel(clipId);
        }
        return toDto(clip(clipId), runner.refCheck(refMap(c.getProjectId())));
    }

    private static void resetForRun(ScriptClip c, int priority) {
        c.setStatus(ScriptClip.Status.PENDING);
        c.setAttempt(0);
        c.setTaskId(null);
        c.setError(null);
        c.setFinishedAt(null);
        c.setRunPriority(priority);
        c.setBlockAnalysis(null);
        c.setEngine(null); // làm lại → thử lại nền tảng của dự án (Veo) từ đầu
        c.setFallbackReason(null);
    }

    /** Model ngôn ngữ phân tích vì sao clip bị kiểm duyệt chặn (tiếng Việt: loại vi phạm, đoạn nghi vấn, prompt đã sửa). */
    public ScriptClipDto analyzeBlock(Long clipId) throws Exception {
        ScriptClip c = clip(clipId);
        if (c.getStatus() != ScriptClip.Status.FAILED && c.getError() == null) {
            throw new IllegalStateException("Clip " + c.getCode() + " không bị lỗi – không có gì để phân tích");
        }
        blockAnalyzer.analyzeNow(clipId);
        return toDto(clip(clipId), runner.refCheck(refMap(c.getProjectId())));
    }

    // ---------- ảnh tham chiếu ----------

    /**
     * File để tải hàng loạt của dự án: what = videos (clip đã xong, theo thứ tự kịch bản), images (ảnh tham chiếu đã gán)
     * hoặc all. Đường dẫn trong zip: video/&lt;tên file&gt;, anh-tham-chieu/&lt;loại&gt;/&lt;mã&gt;.&lt;đuôi&gt;.
     */
    public List<ZipExport.Item> exportItems(Long id, String what) {
        project(id);
        String w = what == null ? "all" : what.toLowerCase(Locale.ROOT);
        List<ZipExport.Item> out = new ArrayList<>();
        if (w.equals("all") || w.equals("videos")) {
            for (ScriptClip c : clips.findByProjectIdOrderBySeq(id)) {
                if (c.getStatus() != ScriptClip.Status.SUCCEEDED || c.getFileId() == null) continue;
                files.findById(c.getFileId()).ifPresent(f -> out.add(new ZipExport.Item("video/" + f.getName(), fileLibrary.pathOf(f))));
            }
        }
        if (w.equals("all") || w.equals("images")) {
            for (ScriptReference r : references.findByProjectIdOrderByKindAscCodeAsc(id)) {
                if (r.getFileId() == null) continue;
                files.findById(r.getFileId()).ifPresent(f -> {
                    String ext = f.getName().contains(".") ? f.getName().substring(f.getName().lastIndexOf('.')) : "";
                    String folder = switch (r.getKind()) {
                        case CHARACTER -> "nhan-vat";
                        case LOCATION -> "boi-canh";
                        case PROP -> "dao-cu";
                        default -> "khac";
                    };
                    out.add(new ZipExport.Item("anh-tham-chieu/" + folder + "/" + r.getCode() + ext, fileLibrary.pathOf(f)));
                });
            }
        }
        return out;
    }

    public List<ScriptReferenceDto> references(Long id) {
        Map<String, Integer> used = new LinkedHashMap<>();
        for (ScriptClip c : clips.findByProjectIdOrderBySeq(id)) for (String r : c.refList()) used.merge(r, 1, Integer::sum);
        List<ScriptReference> list = references.findByProjectIdOrderByKindAscCodeAsc(id);
        Map<String, ScriptReference> byCode = list.stream().collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        ScriptRunner.RefCheck check = runner.refCheck(byCode);
        // Một truy vấn cho mọi file (ảnh đã gán + ảnh chờ duyệt) thay vì hai truy vấn mỗi mã
        List<Long> ids = list.stream().flatMap(r -> java.util.stream.Stream.of(r.getFileId(), r.getPendingFileId(), r.getFaceFileId()))
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, GeneratedFileDto> dtos = ids.isEmpty() ? Map.of() : files.findByIdIn(ids).stream()
                .collect(Collectors.toMap(GeneratedFile::getId, fileLibrary::toDto, (a, b) -> a));
        return list.stream()
                .map(r -> new ScriptReferenceDto(r.getId(), r.getCode(), r.getKind(), r.getName(), r.getDescription(),
                        r.getFileId() == null ? null : dtos.get(r.getFileId()), used.getOrDefault(r.getCode(), 0),
                        r.getImagePrompt(), r.isPromptEdited(), r.getIdentityCode(), r.getImageStatus(),
                        r.getImageStatus() == ScriptReference.ImageStatus.GENERATING && imageRunner.lastLog(r.getId()) != null
                                ? imageRunner.lastLog(r.getId()) : r.getImageError(),
                        check.blocked(r) ? r.getBlockedReason() : null,
                        r.getPendingFileId() == null ? null : dtos.get(r.getPendingFileId()),
                        r.getFaceFileId() == null ? null : dtos.get(r.getFaceFileId())))
                .toList();
    }

    /**
     * Đưa mã vào hàng đợi tạo ảnh Seedream. codes rỗng = mọi mã đang được clip dùng mà chưa có ảnh dùng được.
     * overwrite = false thì bỏ qua mã đã có ảnh.
     */
    @Transactional
    public List<ScriptReferenceDto> generateReferences(Long id, List<String> codes, boolean overwrite) {
        ScriptProject proj = project(id);
        if (proj.isVeo()) { // dự án Veo: ảnh tạo bằng Banana trên Google Flow
            if (veoPool.candidates(proj.getVeoAccounts(), ark.service.veo.VeoModels.model(ark.service.veo.VeoModels.DEFAULT_MODEL)).isEmpty()) {
                throw new IllegalStateException("Dự án Veo tạo ảnh tham chiếu bằng Google Flow – chưa có tài khoản Google dùng được (trang Veo)");
            }
        } else if (ark.service.oneroute.OneRouteService.isImageModel(ScriptImageRunner.model(proj).id())) {
            if (!oneroute.imageConfigured()) throw new IllegalStateException("Chưa nhập API key ảnh 1Route – vào Tài khoản Seedance › 1Route");
        } else if (Api888Service.isImageModel(ScriptImageRunner.model(proj).id())) {
            // model ảnh 888API (GPT Image / Gemini / Seedream 5.5): cần key 888API + nơi để ảnh, KHÔNG cần key BytePlus
            String why = api888.notReady();
            if (why != null) throw new IllegalStateException(why);
        } else if (config.apiKey().isEmpty()) {
            throw new IllegalStateException("Chưa có API key BytePlus – nhập trong trang Cài đặt trước (hoặc chọn model ảnh 888API trong Cấu hình dự án)");
        }
        Set<String> used = clips.findByProjectIdOrderBySeq(id).stream().flatMap(c -> c.refList().stream()).collect(Collectors.toSet());
        Set<String> wanted = codes == null || codes.isEmpty() ? null : Set.copyOf(codes);
        int n = 0;
        for (ScriptReference r : references.findByProjectIdOrderByKindAscCodeAsc(id)) {
            if (wanted != null ? !wanted.contains(r.getCode()) : !used.contains(r.getCode())) continue;
            if (r.getImageStatus() == ScriptReference.ImageStatus.GENERATING || r.getImageStatus() == ScriptReference.ImageStatus.PENDING) continue;
            boolean reviewing = r.getImageStatus() == ScriptReference.ImageStatus.REVIEW;
            boolean has = reviewing || (r.getFileId() != null && runner.fileUsable(r.getFileId()));
            if (has && !overwrite) continue;
            if (reviewing) imageRunner.discardPending(r); // tạo lại → bỏ ảnh đang chờ duyệt
            r.setImageStatus(ScriptReference.ImageStatus.PENDING);
            r.setImageAttempt(0);
            r.setImageError(null);
            imageRunner.resetBusy(r.getId()); // bấm Tạo lại = bắt đầu lại từ đầu, không mang số lần "Google chặn tạm" cũ
            references.save(r);
            n++;
        }
        if (n == 0) throw new IllegalStateException(wanted == null ? "Mọi mã đã có ảnh hoặc đang chờ duyệt – chọn “Tạo lại” ở từng mã nếu muốn tạo ảnh mới" : "Không có mã nào cần tạo");
        return references(id);
    }

    /** Duyệt ảnh AI của mã: đổi tên thành MÃ.đuôi trong thư mục ảnh tham chiếu (tự tạo), gán cho mã. */
    public ScriptReferenceDto approveReference(Long id, String code) throws IOException {
        imageRunner.approve(reference(id, code).getId());
        return referenceDto(id, code);
    }

    /** Bỏ ảnh AI chờ duyệt của mã (xoá file), mã giữ ảnh cũ nếu có. */
    public ScriptReferenceDto rejectReference(Long id, String code) {
        imageRunner.reject(reference(id, code).getId());
        return referenceDto(id, code);
    }

    /** Duyệt mọi ảnh đang chờ duyệt của dự án. Trả về danh sách mã lỗi (nếu có) qua log, vẫn duyệt các mã khác. */
    public List<ScriptReferenceDto> approveAll(Long id) {
        project(id);
        List<String> failed = new ArrayList<>();
        for (ScriptReference r : references.findByProjectIdOrderByKindAscCodeAsc(id)) {
            if (r.getImageStatus() != ScriptReference.ImageStatus.REVIEW) continue;
            try {
                imageRunner.approve(r.getId());
            } catch (Exception e) {
                log.warn("Approve {} failed: {}", r.getCode(), e.getMessage());
                failed.add(r.getCode());
            }
        }
        if (!failed.isEmpty()) throw new IllegalStateException("Không duyệt được: " + String.join(", ", failed) + " – xem lỗi ở từng mã");
        return references(id);
    }

    private ScriptReferenceDto referenceDto(Long id, String code) {
        return references(id).stream().filter(x -> x.code().equals(code)).findFirst().orElseThrow();
    }

    /** Gợi ý ghép file trong thư mục ảnh người dùng chọn với mã tham chiếu (chưa tải nội dung lên). */
    public List<ark.dto.ScriptFileMatchDto> matchFiles(Long id, List<ark.dto.ScriptFileMatchRequest.FileItem> files) {
        project(id);
        return ScriptFileMatcher.match(references.findByProjectIdOrderByKindAscCodeAsc(id),
                files.stream().map(f -> new ScriptFileMatcher.FileIn(f.getKey(), f.getPath())).toList());
    }

    /** Huỷ các ảnh còn chờ trong hàng đợi (ảnh đang tạo dở vẫn chạy cho xong). */
    @Transactional
    public List<ScriptReferenceDto> stopGenerating(Long id) {
        for (ScriptReference r : references.findByProjectIdOrderByKindAscCodeAsc(id)) {
            if (r.getImageStatus() == ScriptReference.ImageStatus.PENDING) {
                r.setImageStatus(ScriptReference.ImageStatus.NONE);
                references.save(r);
            }
        }
        return references(id);
    }

    /**
     * Model ngôn ngữ (Dola-Seed) viết prompt ảnh cho mã từ mô tả trong kịch bản.
     * save = true: lưu luôn (đánh dấu đã sửa – nhập lại Excel không ghi đè); false: chỉ trả về để người dùng xem / sửa.
     */
    public Map<String, Object> aiPrompt(Long id, String code, boolean save) throws IOException, InterruptedException {
        if (config.apiKey().isEmpty()) throw new IllegalStateException("Chưa có API key – nhập trong trang Cài đặt trước");
        ScriptProject p = project(id);
        String prompt = promptWriter.write(p, reference(id, code));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("prompt", prompt);
        if (save) {
            ScriptReference r = reference(id, code); // đọc lại: trong lúc chờ model có thể đã đổi
            r.setImagePrompt(prompt);
            r.setPromptEdited(true);
            references.save(r);
            out.put("reference", referenceDto(id, code));
        }
        return out;
    }

    @Transactional
    public ScriptReferenceDto updateReferencePrompt(Long id, String code, String prompt, boolean generate) {
        ScriptReference r = reference(id, code);
        r.setImagePrompt(prompt.trim());
        r.setPromptEdited(true);
        references.save(r);
        if (generate) generateReferences(id, List.of(code), true);
        return references(id).stream().filter(x -> x.code().equals(code)).findFirst().orElseThrow();
    }

    @Transactional
    public ScriptReferenceDto setReference(Long id, String code, Long fileId) {
        ScriptReference r = reference(id, code);
        if (fileId != null) {
            GeneratedFile f = fileLibrary.get(fileId);
            if (f.getKind() != MediaKind.IMAGE) throw new IllegalArgumentException(f.getName() + " không phải ảnh");
            if (!id.equals(f.getProjectId())) {
                // Ảnh của dự án khác / ảnh lẻ → chép thành ảnh riêng của dự án này (2 dự án trùng mã không dùng chung một file)
                try {
                    GeneratedFile copy = fileLibrary.copyTo(f, id, imageRunner.refDir(project(id)), code);
                    log.info("Mã {} của dự án {}: chép ảnh {} (dự án {}) thành {}", code, id, f.getName(), f.getProjectId(), copy.getName());
                    fileId = copy.getId();
                } catch (IOException e) {
                    throw new IllegalStateException("Không chép được ảnh " + f.getName() + " vào dự án: " + e.getMessage(), e);
                }
            }
        }
        if (r.getImageStatus() == ScriptReference.ImageStatus.REVIEW) { // gán ảnh tay → bỏ ảnh AI đang chờ duyệt
            imageRunner.discardPending(r);
            r.setImageStatus(ScriptReference.ImageStatus.NONE);
        }
        r.setFileId(fileId);
        r.setBlockedReason(null);
        references.save(r);
        return references(id).stream().filter(x -> x.code().equals(code)).findFirst().orElseThrow();
    }

    /** Tải ảnh từ máy lên cho một mã: lưu thành output/assets/&lt;dự án&gt;/&lt;mã&gt;.&lt;đuôi&gt; và gán luôn. */
    @Transactional
    public ScriptReferenceDto uploadReference(Long id, String code, String fileName, InputStream in) throws IOException {
        ScriptProject p = project(id);
        reference(id, code);
        String ext = fileName == null || !fileName.contains(".") ? "" : fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!IMAGE_EXT.contains(ext)) throw new IllegalArgumentException("Chỉ nhận ảnh jpg, png, webp, bmp");
        Path dir = imageRunner.refDir(p); // dự án theo thư mục: <dự án>/Ảnh tham chiếu
        Files.createDirectories(dir);
        Path target = dir.resolve(code + "." + ext);
        for (int v = 2; Files.exists(target); v++) target = dir.resolve(code + "_v" + v + "." + ext);
        Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        GeneratedFile f = fileLibrary.recordFor(id, new SavedOutput(target, null), null, "Ảnh tham chiếu " + code + " – " + p.getName(), null);
        return setReference(id, code, f.getId());
    }

    /**
     * Ảnh mặt cho ảnh chính của nhân vật (như "Ảnh mặt" của Vidora): tạo ảnh AI cho mã này dùng khuôn mặt trong ảnh.
     * Trang phục (CHAR-X-2…) lấy mặt từ ảnh chính → gắn ảnh mặt vào ảnh chính của nó.
     * Lưu ở &lt;thư mục ảnh tham chiếu&gt;/_anh-mat/mat_&lt;mã&gt;.&lt;đuôi&gt; (thư mục con – không bị quét làm ảnh tham chiếu).
     *
     * @return mã đã được gắn ảnh mặt (ảnh chính)
     */
    @Transactional
    public String setFace(Long id, String code, String fileName, InputStream in) throws IOException {
        ScriptProject p = project(id);
        ScriptReference r = reference(id, code);
        ScriptReference owner = r.getIdentityCode() != null ? reference(id, r.getIdentityCode()) : r;
        if (owner.getKind() != ScriptReference.Kind.CHARACTER) throw new IllegalArgumentException("Ảnh mặt chỉ dùng cho nhân vật");
        String ext = fileName == null || !fileName.contains(".") ? "" : fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!Set.of("jpg", "jpeg", "png", "webp").contains(ext)) throw new IllegalArgumentException("Ảnh mặt chỉ nhận jpg, png, webp");
        Path dir = imageRunner.refDir(p).resolve("_anh-mat");
        Files.createDirectories(dir);
        Path target = dir.resolve("mat_" + owner.getCode() + "." + ext);
        for (int v = 2; Files.exists(target); v++) target = dir.resolve("mat_" + owner.getCode() + "_v" + v + "." + ext);
        Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        GeneratedFile f = fileLibrary.recordFor(id, new SavedOutput(target, null), null, "Ảnh mặt " + owner.getCode() + " – " + p.getName(), null);
        owner.setFaceFileId(f.getId());
        references.save(owner);
        return owner.getCode();
    }

    /** Bỏ ảnh mặt của ảnh chính (file vẫn giữ trên máy). */
    @Transactional
    public String clearFace(Long id, String code) {
        ScriptReference r = reference(id, code);
        ScriptReference owner = r.getIdentityCode() != null ? reference(id, r.getIdentityCode()) : r;
        owner.setFaceFileId(null);
        references.save(owner);
        return owner.getCode();
    }

    /**
     * Gán tự động: mã chưa có ảnh được ghép với ảnh trong thư viện có tên file trùng mã
     * (CHAR_YVO_NAVYTEE_01.png, CHAR_YVO_NAVYTEE_01_v2.jpg…). Ảnh mới nhất được ưu tiên.
     */
    @Transactional
    public int autoMatchReferences(Long id) {
        // Chỉ ảnh của chính dự án: dự án khác trùng mã (CHAR_X_01) là nhân vật / ảnh khác
        List<GeneratedFile> images = fileLibrary.imagesOf(id);
        int n = 0;
        for (ScriptReference r : references.findByProjectIdOrderByKindAscCodeAsc(id)) {
            if (r.isAwaitingImage() || (r.getFileId() != null && runner.fileUsable(r.getFileId()))) continue;
            String code = r.getCode();
            GeneratedFile hit = images.stream().filter(f -> nameMatchesCode(f.getName(), code))
                    .filter(f -> Files.isRegularFile(fileLibrary.pathOf(f))).findFirst().orElse(null);
            if (hit != null) {
                r.setFileId(hit.getId());
                references.save(r);
                n++;
            }
        }
        return n;
    }

    static boolean nameMatchesCode(String name, String code) {
        return AssetLibraryService.nameMatchesCode(name, code);
    }

    /**
     * Ghép asset Virtual Portrait (Active, mọi asset group) với mã theo tên asset hoặc tên group – vd asset upload trên
     * console tên CHAR_AUD_PINKSUIT_01.jpg. Asset được tải về thư viện (giữ asset ID) rồi gán cho mã → clip gửi asset://.
     * Mã đã có ảnh với asset Active thì giữ nguyên. Trả về số mã đã ghép.
     */
    public int matchVpAssets(Long id) throws IOException, InterruptedException {
        ScriptProject p = project(id);
        List<Map<String, Object>> assets = assetLibrary.activeAssetsCached(true);
        log.info("Ghép asset VP cho dự án {}: {} asset Active trên BytePlus", id, assets.size());
        if (assets.isEmpty()) return 0;
        Path dir = fileLibrary.root().resolve("assets").resolve(p.getFolder());
        int n = 0;
        for (ScriptReference r : references.findByProjectIdOrderByKindAscCodeAsc(id)) {
            if (r.isAwaitingImage()) continue; // đang tạo / chờ duyệt ảnh AI
            if (r.getFileId() != null && files.findById(r.getFileId())
                    .map(f -> f.getAssetId() != null && "Active".equals(f.getAssetStatus())).orElse(false)) continue;
            Map<String, Object> hit = assetLibrary.findAssetFor(assets, r.getCode(), p);
            if (hit == null) continue;
            GeneratedFile f = assetLibrary.fileForAsset(hit, dir, r.getCode(), id);

            log.info("  {} → asset {}", r.getCode(), ark.integration.byteplus.Json.str(hit, "Id"));
            r.setFileId(f.getId());
            r.setBlockedReason(null);
            references.save(r);
            n++;
        }
        return n;
    }

    private ScriptReference reference(Long id, String code) {
        return references.findByProjectIdAndCode(id, code)
                .orElseThrow(() -> new NoSuchElementException("Dự án không có mã tham chiếu " + code));
    }

    // ---------- chuyển đổi DTO ----------

    private Map<String, ScriptReference> refMap(Long id) {
        return references.findByProjectIdOrderByKindAscCodeAsc(id).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
    }

    public ScriptProjectDto toDto(ScriptProject p) {
        Map<String, ScriptReference> refs = refMap(p.getId());
        ScriptRunner.RefCheck check = runner.refCheck(refs);
        List<ScriptClip> all = clips.findByProjectIdOrderBySeq(p.getId());
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("TOTAL", (long) all.size());
        for (ScriptClip.Status s : ScriptClip.Status.values()) counts.put(s.name(), 0L);
        int blocked = 0, warn = 0;
        for (ScriptClip c : all) {
            counts.merge(c.getStatus().name(), 1L, Long::sum);
            if (c.getStatus() == ScriptClip.Status.PENDING && !check.missing(c).isEmpty()) blocked++;
            if (!c.warningList().isEmpty()) warn++;
        }
        Set<String> usedCodes = all.stream().flatMap(c -> c.refList().stream()).collect(Collectors.toSet());
        // Thiếu ảnh = chưa có ảnh dùng được và cũng không đang tạo / chờ duyệt
        int missing = (int) refs.values().stream()
                .filter(r -> usedCodes.contains(r.getCode()) && check.noFile(r.getCode()) && !r.isAwaitingImage()).count();
        return ScriptProjectDto.builder().id(p.getId()).name(p.getName()).sourceFile(p.getSourceFile()).folder(p.getFolder())
                .model(p.getModel()).resolution(p.getResolution()).ratio(p.getRatio()).generateAudio(p.isGenerateAudio())
                .maxParallel(p.getMaxParallel()).imageParallel(p.getImageParallel()).maxAttempts(p.getMaxAttempts()).status(p.getStatus())
                .imageModel(ScriptImageRunner.model(p).id())
                .imageSize(p.getImageSize() == null ? ScriptImageRunner.model(p).defaultSize() : p.getImageSize())
                .promptModel(p.getPromptModel())
                .imagesPending((int) refs.values().stream().filter(r -> r.getImageStatus() == ScriptReference.ImageStatus.PENDING
                        || r.getImageStatus() == ScriptReference.ImageStatus.GENERATING).count())
                .imagesFailed((int) refs.values().stream().filter(r -> r.getImageStatus() == ScriptReference.ImageStatus.FAILED).count())
                .imagesReview((int) refs.values().stream().filter(r -> r.getImageStatus() == ScriptReference.ImageStatus.REVIEW).count())
                .autoApproveImages(p.isAutoApproveImages()).refSaveMode(p.getRefSaveMode()).refSaveDir(p.getRefSaveDir())
                .pausedReason(p.getPausedReason()).cooldownUntil(p.getCooldownUntil()).createdAt(p.getCreatedAt())
                .counts(counts).refsTotal(refs.size()).refsMissing(missing).blockedClips(blocked).warningClips(warn)
                .onlySelected(p.isOnlySelected())
                .provider(p.getProvider()).botsdModel(p.getBotsdModel()).botsdResolution(p.getBotsdResolution())
                .botsdRealPerson(p.getBotsdRealPerson()).api888Model(p.getApi888Model())
                .boyesirModel(p.getBoyesirModel()).boyesirResolution(p.getBoyesirResolution()).onerouteModel(p.getOnerouteModel())
                .engine(p.getEngine()).veoModel(p.getVeoModel()).veoAccounts(p.getVeoAccounts()).veoFallback(p.isVeoFallback())
                .fallbackClips((int) all.stream().filter(c -> "SEEDANCE".equals(c.getEngine())).count())
                .veoImageModel(p.getVeoImageModel())
                .rootDir(p.getRootDir()).sceneFile(p.getSceneFile()).refFile(p.getRefFile()).voiceFile(p.getVoiceFile())
                .lastOpenedAt(p.getLastOpenedAt())
                .refFolder(p.getRefFolder()).videoFolder(p.getVideoFolder())
                .refDirPath(p.isFolderProject() ? ProjectFolderService.refDirOf(p).toString() : null)
                .videoDirPath(p.isFolderProject() ? ProjectFolderService.videoDirOf(p).toString() : null)
                .selectedPending((int) all.stream().filter(c -> c.isRunSelected() && (c.getStatus() == ScriptClip.Status.PENDING
                        || c.getStatus() == ScriptClip.Status.GENERATING)).count())
                .build();
    }

    private ScriptClipDto toDto(ScriptClip c, ScriptRunner.RefCheck check) {
        String err = c.getError();
        if (c.getStatus() == ScriptClip.Status.GENERATING && runner.lastLog(c.getId()) != null) err = runner.lastLog(c.getId());
        // lỗi kỹ thuật → lời dễ hiểu (đang chạy thì err là dòng tiến độ, không dịch)
        ark.integration.flow.FlowErrors.Friendly f = c.getStatus() == ScriptClip.Status.GENERATING ? null : ark.integration.flow.FlowErrors.friendly(err);
        return ScriptClipDto.builder().id(c.getId()).code(c.getCode()).seq(c.getSeq()).sceneTitle(c.getSceneTitle())
                .timecode(c.getTimecode()).duration(c.getDuration()).refCodes(c.refList())
                .missingRefs(check.missing(c)).prompt(c.getPrompt()).promptVi(c.getPromptVi())
                .dialogue(c.getDialogue()).note(c.getNote()).warnings(c.warningList()).status(c.getStatus())
                .attempt(c.getAttempt()).taskId(c.getTaskId()).error(err).errorTitle(f == null ? null : f.title()).errorHint(f == null ? null : f.hint())
                .errorCode(f == null ? null : f.code()).file(fileDto(c.getFileId()))
                .startedAt(c.getStartedAt()).finishedAt(c.getFinishedAt())
                .blockAnalysis(parseAnalysis(c.getBlockAnalysis())).analyzing(blockAnalyzer.isAnalyzing(c.getId()))
                .runSelected(c.isRunSelected())
                .engine(runner.engineOf(c)).fallbackReason(c.getFallbackReason())
                .sentVia(sentVia(c)).refsEdited(c.isRefsEdited())
                .promptEdited(c.isPromptEdited()).excelPrompt(c.getExcelPrompt()).removedFromSource(c.isRemovedFromSource()).build();
    }

    /** Nguồn + model đã gửi clip lần gần nhất; clip làm trước khi có ghi nhận này thì suy từ model của file video. */
    private String sentVia(ScriptClip c) {
        if (c.getSentVia() != null) return c.getSentVia();
        if (c.getFileId() == null) return null;
        String m = files.findById(c.getFileId()).map(ark.entity.GeneratedFile::getModel).orElse(null);
        return sentViaOfFileModel(m);
    }

    /** "888-seedance2.0-933" → "888API · seedance2.0-933"; "veo-…" → "Veo · …"; còn lại (BytePlus) giữ nguyên model. */
    static String sentViaOfFileModel(String m) {
        if (m == null || m.isBlank()) return null;
        if (m.startsWith("888-")) return "888API · " + m.substring(4);
        if (m.startsWith("veo-")) return "Veo · " + m.substring(4);
        if (m.startsWith("botsd-")) return "BOTSD · " + m.substring(6);
        if (m.startsWith("boyesir-")) return "boyesir · " + m.substring(8);
        if (m.startsWith("1r-")) return "1Route · " + m.substring(3);
        return "BytePlus · " + m;
    }

    private static Object parseAnalysis(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return ark.integration.byteplus.Json.parse(json);
        } catch (IllegalArgumentException e) {
            return Map.of("summary", json);
        }
    }

    private GeneratedFileDto fileDto(Long fileId) {
        if (fileId == null) return null;
        return files.findById(fileId).map(fileLibrary::toDto).orElse(null);
    }

    private static Integer numberOf(String code) {
        Matcher m = Pattern.compile("^(\\d+)").matcher(code);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    /** Chỉ mã thuần số (019 khớp "19", nhưng 019A thì không). */
    private static Integer numberOfExact(String code) {
        return code.matches("\\d+") ? Integer.valueOf(code) : null;
    }
}
