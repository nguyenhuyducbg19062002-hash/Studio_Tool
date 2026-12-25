package ark.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import ark.config.Config;
import ark.entity.GeneratedFile;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.entity.ScriptReference.ImageStatus;
import ark.exception.GlobalExceptionHandler;
import ark.integration.byteplus.ArkClient;
import ark.integration.byteplus.ArkException;
import ark.integration.byteplus.ImageGenerator;
import ark.integration.byteplus.Models;
import ark.integration.byteplus.SavedOutput;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Hàng đợi tạo ảnh tham chiếu bằng Seedream cho các mã đang PENDING (chạy độc lập với trạng thái video của dự án).
 * <ul>
 * <li>Nhân vật nhiều bộ trang phục: ảnh bộ đầu (identityCode) được tạo trước và dùng làm tham chiếu khuôn mặt cho các bộ sau.</li>
 * <li>Ảnh xong được lưu vào thư mục chờ duyệt output/assets/&lt;dự án&gt;/_cho-duyet/&lt;mã&gt;_&lt;thời gian&gt;.jpeg (REVIEW),
 * chưa dùng cho clip. Khi duyệt ({@link #approve}): đổi tên thành output/assets/&lt;dự án&gt;/&lt;mã&gt;.jpeg (tự tạo thư mục),
 * ảnh cũ chuyển vào _cu/ và gán cho mã. Không đẩy Virtual Portrait ở đây – bộ chạy video tự đẩy khi gửi clip.
 * Dự án bật "tự duyệt" thì duyệt ngay.</li>
 * <li>429: chờ 60s; 5xx / mạng: thử lại tới maxAttempts; nội dung bị từ chối / sai tham số: FAILED.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScriptImageRunner {
    public static final String DEFAULT_IMAGE_MODEL = "seedream-5-0-260128";
    private static final long COOLDOWN_SECONDS = 60;
    /** Google Flow chặn tạm (THROTTLED / bận): ngưng gửi ảnh mới của dự án trong khoảng này rồi tự tạo lại. */
    static final long BUSY_COOLDOWN_SECONDS = 30;
    /** Nghỉ tăng dần khi Google chặn liên tục: 30s → 60s → 120s → tối đa 300s. */
    static final long BUSY_COOLDOWN_MAX_SECONDS = 300;
    /** Một mã bị Google chặn tạm liên tiếp quá số lần này → Lỗi (trước đây thử lại vô hạn, 09/12/2026: CHAR-ELEANOR-1 lặp 40 lần). */
    static final int MAX_BUSY_RETRIES = 8;
    /** Dự án vừa bị Google chặn tạm: chỉ gửi tối đa chừng này ảnh cùng lúc cho tới khi có ảnh tạo được. */
    static final int THROTTLED_PARALLEL = 2;
    /** Ảnh 888API: số ảnh gửi thêm mỗi nhịp dispatch (1,5s) – gửi giãn, không dồn cả loạt vào một giây (nginx 429). */
    static final int API888_STARTS_PER_TICK = 2;
    /** Thư mục con (trong thư mục ảnh tham chiếu của dự án) chứa ảnh AI chờ duyệt / ảnh cũ đã thay. */
    public static final String REVIEW_DIR = "_cho-duyet";
    public static final String ARCHIVE_DIR = "_cu";
    private static final java.time.format.DateTimeFormatter STAMP = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final Config config;
    private final ScriptProjectRepository projects;
    private final ScriptReferenceRepository references;
    private final FileLibraryService fileLibrary;
    private final ScriptRunner videoRunner;
    private final ark.service.veo.VeoImageMaker veoImages;
    private final Api888Service api888;
    private final ark.service.oneroute.OneRouteService oneroute;

    private final ExecutorService pool = Executors.newCachedThreadPool(); // giới hạn bằng "song song" của dự án
    /** refId → projectId đang tạo trong tiến trình này. */
    private final Map<Long, Long> active = new ConcurrentHashMap<>();
    private final Map<Long, String> lastLog = new ConcurrentHashMap<>();
    private final Map<Long, Instant> cooldown = new ConcurrentHashMap<>();
    /** refId → số lần Google chặn tạm liên tiếp (không tính vào số lần thử thật). */
    private final Map<Long, Integer> busyCount = new ConcurrentHashMap<>();
    /** projectId → số lần Google chặn tạm liên tiếp của dự án (để nghỉ tăng dần và hạ số ảnh gửi cùng lúc). */
    private final Map<Long, Integer> projectBusy = new ConcurrentHashMap<>();
    /**
     * projectId → số ảnh được gửi cùng lúc sau một lần bị chặn: từ THROTTLED_PARALLEL, mỗi ảnh tạo được +1 tới Chạy song song.
     * (10/12/2026, IDEA 40: 20 ảnh song song / 1 tài khoản → bị chặn → nghỉ 5 phút → 1 ảnh tạo được là nhảy lại 20 → bị chặn tiếp.)
     */
    private final Map<Long, Integer> rampLimit = new ConcurrentHashMap<>();
    /**
     * Google Flow: số ảnh gửi cùng lúc = "Ảnh cùng lúc mỗi tài khoản" (trang Veo, tối đa 30) × số tài khoản, tối đa 50 cả app.
     * (10/12/2026 cứng 4 ảnh / tài khoản; từ 16/12 tốc độ gửi do FlowRpcGate giãn cách 1 s + gửi dò sau khi bị chặn.)
     */

    /**
     * Số ảnh của dự án được gửi cùng lúc: "Luồng tạo ảnh" (dự án cũ chưa đặt = luồng video); dự án Veo (ảnh qua Google Flow) không quá "Ảnh cùng lúc mỗi tài khoản" × số tài
     * khoản; đang bị chặn → THROTTLED_PARALLEL; vừa hết bị chặn → tăng dần theo rampLimit (mỗi ảnh tạo được +1).
     */
    static int imageLimit(ScriptProject p, int busyStreak, Integer ramp, int flowAccounts, int flowPerAccount) {
        int limit = Math.max(1, p.getImageParallel());
        if (flowAccounts > 0) limit = Math.min(limit, Math.min(ark.service.veo.VeoSettings.MAX_TOTAL_THREADS, flowPerAccount * flowAccounts));
        if (busyStreak > 0) return Math.min(limit, THROTTLED_PARALLEL);
        if (ramp != null) return Math.min(limit, Math.max(THROTTLED_PARALLEL, ramp));
        return limit;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recover() {
        int n = references.updateImageStatus(ImageStatus.GENERATING, ImageStatus.PENDING);
        if (n > 0) log.info("Requeued {} reference image(s) after restart", n);
    }

    public String lastLog(Long refId) {
        return lastLog.get(refId);
    }

    /** Model ảnh của dự án; model đã bỏ khỏi danh sách (dự án lưu từ bản cũ) → dùng mặc định thay vì lỗi mọi màn hình. */
    public static Models.ImageModel model(ScriptProject p) {
        String id = p.getImageModel() == null ? DEFAULT_IMAGE_MODEL : p.getImageModel();
        for (Models.ImageModel m : Models.IMAGE) if (m.id().equals(id)) return m;
        Models.ImageModel m888 = Api888Service.imageModel(id);
        if (m888 != null) return m888;
        Models.ImageModel m1r = ark.service.oneroute.OneRouteService.imageModel(id);
        if (m1r != null) return m1r;
        return Models.image(DEFAULT_IMAGE_MODEL);
    }

    @Scheduled(fixedDelay = 1500, initialDelay = 6000)
    public synchronized void dispatch() {
        Map<Long, List<ScriptReference>> pending = references.findByImageStatus(ImageStatus.PENDING).stream()
                .collect(Collectors.groupingBy(ScriptReference::getProjectId));
        for (Map.Entry<Long, List<ScriptReference>> e : pending.entrySet()) {
            try {
                dispatch(e.getKey(), e.getValue());
            } catch (Exception ex) {
                log.error("Image dispatch failed for project {}", e.getKey(), ex);
            }
        }
    }

    private void dispatch(Long projectId, List<ScriptReference> queue) {
        Instant cd = cooldown.get(projectId);
        if (cd != null && cd.isAfter(Instant.now())) return;
        ScriptProject p = projects.findById(projectId).orElse(null);
        if (p == null) return;
        Map<String, ScriptReference> all = references.findByProjectIdOrderByKindAscCodeAsc(projectId).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        long running = active.values().stream().filter(projectId::equals).count();
        // Vừa bị Google chặn tạm: gửi ít ảnh cùng lúc tới khi tạo được ảnh (09/12/2026: 30 ảnh song song trên 1 tài khoản
        // → Google báo UNUSUAL_ACTIVITY liên tục ~6 phút, mọi ảnh đều hỏng 6 lần)
        int limit = imageLimit(p, projectBusy.getOrDefault(projectId, 0), rampLimit.get(projectId),
                p.isVeo() ? veoImages.accountCount(p) : 0, veoImages.imagesPerAccount());
        if (rampLimit.containsKey(projectId) && limit >= p.getImageParallel()) rampLimit.remove(projectId);
        // 888API: dự án cũ chưa đặt "Luồng tạo ảnh" (luồng video 3 không nên kìm ảnh) → giữ đủ tổng luồng các tài khoản 888API
        // (Api888Pool); đã đặt riêng thì theo đúng số người dùng đặt (pool vẫn tự chờ khi tài khoản đủ việc).
        if (!p.isVeo() && !p.hasImageParallel() && Api888Service.isImageModel(model(p).id()) && !rampLimit.containsKey(projectId))
            limit = Math.max(limit, api888.imageCapacity());
        // Ảnh gốc trước, rồi theo loại / mã; mã có ảnh đầu vào (PAM Seedance) sau cùng
        List<ScriptReference> ordered = new ArrayList<>(queue);
        ordered.sort((a, b) -> Boolean.compare(a.getIdentityCode() != null || !a.inputList().isEmpty(), b.getIdentityCode() != null || !b.inputList().isEmpty()));
        // 888API (21/12/2026): gửi dồn vài chục ảnh trong một giây → nginx 429 Too Many Requests / image_queue_busy cho cả loạt,
        // nghỉ 60s rồi lại dồn → 429 tiếp (8 phút không ra ảnh nào). Mỗi nhịp 1,5s chỉ gửi thêm API888_STARTS_PER_TICK ảnh.
        int starts = !p.isVeo() && Api888Service.isImageModel(model(p).id()) ? API888_STARTS_PER_TICK : Integer.MAX_VALUE;
        for (ScriptReference r : ordered) {
            if (running >= limit || starts <= 0) return;
            if (active.containsKey(r.getId())) continue;
            if (!r.inputList().isEmpty() || isBoard(r, all.keySet())) { // PAM Seedance: tạo theo đợt, chờ mọi ảnh đầu vào đã có và đã duyệt
                String wait = waitingInput(r, all);
                if (wait != null) {
                    queueMissingInputs(r, all);
                    if (!wait.equals(r.getImageError())) update(r.getId(), x -> x.setImageError(wait));
                    continue;
                }
            } else if (r.getIdentityCode() != null) {
                ScriptReference base = all.get(r.getIdentityCode());
                // Ảnh biến thể (CHAR-X-2…) chỉ tạo khi ảnh gốc ĐÃ DUYỆT và còn file. Trước đây chỉ chờ khi ảnh gốc đang
                // tạo/chờ duyệt: ảnh gốc bị Flow THROTTLED → rơi khỏi hàng → biến thể tạo không kèm mặt → ra người khác
                // (IDEA _05_12_01, 06/12/2026: 10 ảnh biến thể sai mặt, 74 clip hỏng).
                if (base == null || !baseReady(base)) {
                    String note = base == null ? "Không có ảnh gốc " + r.getIdentityCode() + " trong dự án — không tạo biến thể (sẽ ra người khác)"
                            : "Chờ ảnh gốc " + base.getCode() + " được tạo và duyệt (để giữ khuôn mặt)";
                    if (!note.equals(r.getImageError())) update(r.getId(), x -> x.setImageError(note));
                    continue;
                }
            }
            active.put(r.getId(), projectId);
            if (references.moveImageIf(r.getId(), ImageStatus.PENDING, ImageStatus.GENERATING) == 0) {
                active.remove(r.getId());
                continue;
            }
            lastLog.put(r.getId(), "Đang chuẩn bị…");
            running++;
            starts--;
            Long id = r.getId();
            pool.submit(() -> run(id));
        }
    }

    private void run(Long refId) {
        Consumer<String> say = m -> lastLog.put(refId, m);
        ScriptProject project = null;
        try {
            ScriptReference r = references.findById(refId).orElseThrow();
            project = projects.findById(r.getProjectId()).orElseThrow();
            Map<String, ScriptReference> sib = references.findByProjectIdOrderByKindAscCodeAsc(r.getProjectId()).stream()
                    .collect(Collectors.toMap(ScriptReference::getCode, x -> x, (a, b) -> a));
            if (isBoard(r, sib.keySet())) { // bảng bối cảnh PAM: ghép bằng máy từ góc chính + góc phụ, không tạo AI
                String wait = waitingInput(r, sib);
                if (wait != null) {
                    update(refId, x -> { x.setImageStatus(ImageStatus.PENDING); x.setImageError(wait); });
                    return;
                }
                makeBoard(r, project, say);
                return;
            }
            if (r.isPamPlan()) { // sơ đồ vị trí máy PAM vẽ bằng code: không tạo bằng AI, chỉ nhận file trong Ảnh tham chiếu
                fail(refId, "Sơ đồ vị trí máy do PAM vẽ (không tạo bằng AI): giao lại bộ từ PAM để có file " + r.getCode()
                        + ".png trong Ảnh tham chiếu, rồi đồng bộ thư mục");
                return;
            }
            if (r.isPamCameraView() && r.inputList().isEmpty()) { // 21/12/2026 tEST2: view-f4c9b1 không có dòng prompt → prompt chung theo tên mã → phố núi
                fail(refId, "Ảnh góc quay " + r.getCode() + " không có dòng prompt trong reference-prompts.xlsx của PAM (thiếu mô hình 3D + sơ đồ máy): "
                        + "không tạo bằng prompt chung vì sẽ ra sai bối cảnh. Chạy lại PAM bản mới rồi nhập lại bộ file");
                return;
            }
            if (r.getImagePrompt() == null || r.getImagePrompt().isBlank()) {
                throw new IllegalArgumentException("Chưa có prompt ảnh cho mã " + r.getCode());
            }
            if (!r.inputList().isEmpty()) { // kiểm lại lúc chạy: ảnh đầu vào có thể vừa bị tạo lại
                Map<String, ScriptReference> all = references.findByProjectIdOrderByKindAscCodeAsc(r.getProjectId()).stream()
                        .collect(Collectors.toMap(ScriptReference::getCode, x -> x, (a, b) -> a));
                String wait = waitingInput(r, all);
                if (wait != null) {
                    update(refId, x -> { x.setImageStatus(ImageStatus.PENDING); x.setImageError(wait); });
                    return;
                }
            } else if (r.getIdentityCode() != null) { // kiểm lại lúc chạy: ảnh gốc có thể vừa bị bỏ duyệt / tạo lại
                ScriptReference base = references.findByProjectIdAndCode(r.getProjectId(), r.getIdentityCode()).orElse(null);
                if (base == null || !baseReady(base)) {
                    String code = r.getIdentityCode();
                    update(refId, x -> {
                        x.setImageStatus(ImageStatus.PENDING);
                        x.setImageError("Chờ ảnh gốc " + code + " được tạo và duyệt (để giữ khuôn mặt)");
                    });
                    return;
                }
            }
            if (project.isVeo()) { // dự án Veo: ảnh tham chiếu tạo bằng Banana trên Google Flow
                makeWithFlow(r, project, say);
                return;
            }
            if (Api888Service.isImageModel(model(project).id()) || ark.service.oneroute.OneRouteService.isImageModel(model(project).id())) {
                // model ảnh 888API / 1Route (GPT Image / Gemini / Seedream): gửi file ảnh trên máy
                makeWith888(r, project, say);
                return;
            }
            ImageGenerator.Params p = new ImageGenerator.Params();
            p.model = model(project);
            p.prompt = r.getImagePrompt();
            p.size = project.getImageSize() == null ? p.model.defaultSize() : project.getImageSize();
            p.sequential = false;
            p.maxImages = 1;
            p.watermark = false;
            List<String> refs = new ArrayList<>();
            if (!r.inputList().isEmpty()) { // PAM Seedance: ảnh đầu vào đúng thứ tự, prompt đã nói ảnh nào là gì
                for (String code : r.inputList()) refs.add(identityImage(r.getProjectId(), code));
            } else if (r.getIdentityCode() != null) {
                String id = identityImage(r.getProjectId(), r.getIdentityCode());
                if (id != null) {
                    refs.add(id);
                    p.prompt = withNote(p.prompt, baseNote(r), true);
                } else say.accept("Ảnh gốc " + r.getIdentityCode() + " chưa có – tạo không kèm tham chiếu khuôn mặt");
            } else {
                Path face = faceFile(r);
                if (face != null) {
                    refs.add(face.toString());
                    p.prompt = withNote(p.prompt, FACE_NOTE, false);
                }
            }
            p.refs = refs;

            Path tmp = Files.createTempDirectory("ark-ref-");
            List<SavedOutput> out;
            try {
                out = ImageGenerator.run(ArkClient.from(config), p, tmp, say);
                SavedOutput first = out.get(0);
                Path dir = pendingDir(project);
                Path target = unique(dir, r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), ext(first.file()));
                Files.move(first.file(), target, StandardCopyOption.REPLACE_EXISTING);
                GeneratedFile f = fileLibrary.recordFor(project.getId(), new SavedOutput(target, first.sourceUrl()), p.model.id(), p.prompt, null);
                Long oldPending = r.getPendingFileId();
                update(refId, x -> {
                    x.setPendingFileId(f.getId());
                    x.setImageStatus(ImageStatus.REVIEW);
                    x.setImageError(null);
                });
                if (oldPending != null && !oldPending.equals(f.getId())) deleteFileQuietly(oldPending);
                say.accept("Đã tạo ảnh " + target.getFileName() + " – chờ duyệt");
                if (project.isAutoApproveImages() || r.isPipelineStep()) {
                    // Ảnh đã tạo xong: tự duyệt lỗi (vd không chép được vào thư mục riêng) không được biến mã thành “Tạo ảnh lỗi”
                    try {
                        approve(refId);
                    } catch (Exception ex) {
                        String why = GlobalExceptionHandler.describe(ex);
                        log.warn("Auto-approve reference {} failed: {}", refId, why);
                        update(refId, x -> {
                            if (x.getImageError() == null) x.setImageError("Tự duyệt lỗi – bấm Duyệt lại: " + why);
                        });
                    }
                }
            } finally {
                deleteQuietly(tmp);
            }
        } catch (Exception e) {
            handleError(refId, project, e);
        } finally {
            active.remove(refId);
            lastLog.remove(refId);
        }
    }

    /** Tạo ảnh tham chiếu bằng Google Flow (Banana) cho dự án Veo rồi đưa vào mục chờ duyệt như ảnh Seedream. */
    private void makeWithFlow(ScriptReference r, ScriptProject project, Consumer<String> say) throws Exception {
        Long refId = r.getId();
        List<Path> refs = new ArrayList<>();
        String prompt = r.getImagePrompt();
        if (!r.inputList().isEmpty()) refs.addAll(inputFiles(r));
        else if (r.getIdentityCode() != null) {
            Path base = identityFile(r.getProjectId(), r.getIdentityCode());
            if (base != null) {
                refs.add(base);
                prompt = withNote(prompt, baseNote(r), true);
            } else say.accept("Ảnh gốc " + r.getIdentityCode() + " chưa có – tạo không kèm tham chiếu khuôn mặt");
        } else {
            Path face = faceFile(r);
            if (face != null) {
                refs.add(face);
                prompt = withNote(prompt, FACE_NOTE, false);
            }
        }
        Path target = unique(pendingDir(project), r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), "jpg");
        veoImages.make(project, prompt, refs, target, say);
        toReview(r, project, target, ark.service.veo.VeoImageMaker.modelLabel(project), say);
    }

    /** Tạo ảnh tham chiếu bằng model ảnh 888API (gửi file ảnh gốc / ảnh mặt trên máy) rồi đưa vào mục chờ duyệt. */
    private void makeWith888(ScriptReference r, ScriptProject project, Consumer<String> say) throws Exception {
        Models.ImageModel m = model(project);
        List<Path> refs = new ArrayList<>();
        String prompt = r.getImagePrompt();
        if (!r.inputList().isEmpty()) refs.addAll(inputFiles(r));
        else if (r.getIdentityCode() != null) {
            Path base = identityFile(r.getProjectId(), r.getIdentityCode());
            if (base != null) {
                refs.add(base);
                prompt = withNote(prompt, baseNote(r), true);
            } else say.accept("Ảnh gốc " + r.getIdentityCode() + " chưa có – tạo không kèm tham chiếu khuôn mặt");
        } else {
            Path face = faceFile(r);
            if (face != null) {
                refs.add(face);
                prompt = withNote(prompt, FACE_NOTE, false);
            }
        }
        String level = project.getImageSize() != null && m.sizes().contains(project.getImageSize()) ? project.getImageSize() : m.defaultSize();
        // ảnh tham chiếu (bảng nhân vật / bối cảnh) luôn ngang 16:9 như bố cục trong prompt ảnh
        Path target = unique(pendingDir(project), r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), "png");
        Long refId = r.getId();
        ImageJobMemo memo = new ImageJobMemo() { // nhớ job đã gửi vào DB: thử lại thì theo dõi tiếp, không tính tiền 2 lần
            public String get() { return references.findById(refId).map(ScriptReference::getRemoteJob).orElse(null); }
            public void set(String v) { update(refId, x -> x.setRemoteJob(v)); }
        };
        if (ark.service.oneroute.OneRouteService.isImageModel(m.id())) oneroute.makeImage(m.id(), prompt, "16:9", level, refs, target, say, memo);
        else api888.makeImage(m.id(), prompt, "16:9", level, refs, target, say, memo);
        String real = imageExt(target); // 888API có thể trả JPEG / WebP dù đặt tên .png
        if (!"png".equals(real)) {
            Path fixed = unique(target.getParent(), target.getFileName().toString().replaceAll("\\.png$", ""), real);
            Files.move(target, fixed, StandardCopyOption.REPLACE_EXISTING);
            target = fixed;
        }
        toReview(r, project, target, m.id(), say);
    }

    /** Đuôi theo nội dung file: png / jpg / webp (không rõ thì png). */
    static String imageExt(Path p) throws IOException {
        byte[] h = new byte[12];
        try (java.io.InputStream in = Files.newInputStream(p)) {
            int n = in.readNBytes(h, 0, 12);
            if (n >= 3 && (h[0] & 0xff) == 0xFF && (h[1] & 0xff) == 0xD8 && (h[2] & 0xff) == 0xFF) return "jpg";
            if (n >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F' && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') return "webp";
        }
        return "png";
    }

    /** Ảnh vừa tạo → ghi vào thư viện, gán làm ảnh chờ duyệt của mã (xoá ảnh chờ duyệt cũ), dự án bật tự duyệt thì duyệt luôn. */
    private void toReview(ScriptReference r, ScriptProject project, Path target, String modelLabel, Consumer<String> say) {
        Long refId = r.getId();
        busyCount.remove(refId);
        projectBusy.remove(project.getId()); // tạo được ảnh → hết bị chặn, nghỉ lần sau lại từ 30s
        rampLimit.computeIfPresent(project.getId(), (k, v) -> v + 1); // số song song tăng dần lại, không nhảy thẳng lên đủ
        GeneratedFile f = fileLibrary.recordFor(project.getId(), new SavedOutput(target, null), modelLabel, r.getImagePrompt(), null);
        Long oldPending = r.getPendingFileId();
        update(refId, x -> {
            x.setPendingFileId(f.getId());
            x.setImageStatus(ImageStatus.REVIEW);
            x.setImageError(null);
        });
        if (oldPending != null && !oldPending.equals(f.getId())) deleteFileQuietly(oldPending);
        say.accept("Đã tạo ảnh " + target.getFileName() + " – chờ duyệt");
        // bước trung gian của PAM Seedance (LOC-X.space / .primary / .cam-…) tự duyệt để đợt sau chạy tiếp
        if (project.isAutoApproveImages() || r.isPipelineStep()) {
            try {
                approve(refId);
            } catch (Exception ex) {
                String why = GlobalExceptionHandler.describe(ex);
                update(refId, x -> {
                    if (x.getImageError() == null) x.setImageError("Tự duyệt lỗi – bấm Duyệt lại: " + why);
                });
            }
        }
    }

    // ---------- bảng bối cảnh PAM Seedance (18/12/2026) ----------
    // Prompt video của PAM gắn ảnh LOC-X (bảng 2 góc). Excel của PAM không có dòng nào tạo LOC-X: PAM ghép nó bằng máy từ
    // LOC-X.primary (trên) + LOC-X.secondary (dưới) (tools/pack_env_board.py). Trước đây Studio Tool tự đặt prompt "ảnh toàn cảnh"
    // cho LOC-X và tạo bằng AI → bối cảnh trong clip không khớp không gian 3D. Giờ ghép giống PAM: mỗi góc 1920x1080, khe trắng 30 px.
    static final int BOARD_W = 1920, BOARD_H = 1080, BOARD_GAP = 30;
    static final String BOARD_PROMPT = "Bảng bối cảnh PAM (không tạo bằng AI): ghép bằng máy góc chính .primary (trên) + góc phụ .secondary (dưới), "
            + "mỗi góc 1920x1080, khe trắng 30 px — tự ghép khi hai góc đã duyệt.";

    /** LOC-X là bảng bối cảnh khi dự án có cả LOC-X.primary và LOC-X.secondary. */
    static boolean isBoard(ScriptReference r, Set<String> codes) {
        return r.getKind() == ScriptReference.Kind.LOCATION && r.inputList().isEmpty() && r.getCode() != null && !r.getCode().contains(".")
                && codes.contains(r.getCode() + ".primary") && codes.contains(r.getCode() + ".secondary");
    }

    /** Ảnh đầu vào của mã: cột "ID reference", hoặc hai góc của bảng bối cảnh. */
    static List<String> inputsOf(ScriptReference r, Set<String> codes) {
        if (!r.inputList().isEmpty()) return r.inputList();
        return isBoard(r, codes) ? List.of(r.getCode() + ".primary", r.getCode() + ".secondary") : List.of();
    }

    /** Vừa duyệt góc chính / góc phụ → xếp bảng LOC-X vào hàng ghép (tự chờ góc còn lại). */
    private void queueBoard(ScriptReference view) {
        String c = view.getCode();
        if (c == null || !(c.endsWith(".primary") || c.endsWith(".secondary"))) return;
        String board = c.substring(0, c.lastIndexOf('.'));
        references.findByProjectIdAndCode(view.getProjectId(), board).ifPresent(b -> {
            if (b.getKind() != ScriptReference.Kind.LOCATION || b.isAwaitingImage()) return;
            update(b.getId(), x -> {
                x.setImagePrompt(BOARD_PROMPT);
                x.setImageStatus(ImageStatus.PENDING);
                x.setImageError(null);
            });
        });
    }

    /** Ghép bảng bằng máy (không AI) rồi duyệt luôn: ảnh nằm ở Ảnh tham chiếu/LOC-X.png, PAM đọc được ngay. */
    private void makeBoard(ScriptReference r, ScriptProject project, Consumer<String> say) throws Exception {
        say.accept("Ghép bảng bối cảnh từ " + r.getCode() + ".primary + .secondary");
        Path prim = identityFile(r.getProjectId(), r.getCode() + ".primary");
        Path sec = identityFile(r.getProjectId(), r.getCode() + ".secondary");
        if (prim == null || sec == null) throw new IllegalStateException("Ảnh góc chính / góc phụ của " + r.getCode() + " không còn file trên máy");
        Path target = unique(pendingDir(project), r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), "png");
        packBoard(prim, sec, target);
        if (!BOARD_PROMPT.equals(r.getImagePrompt())) update(r.getId(), x -> x.setImagePrompt(BOARD_PROMPT));
        toReview(references.findById(r.getId()).orElseThrow(), project, target, "ghép bảng (máy)", say);
        if (!project.isAutoApproveImages()) approve(r.getId());
    }

    /** Như pack_env_board.py của PAM: góc chính trên, góc phụ dưới, mỗi góc 1920x1080 (cắt giữa nếu không đúng 16:9), khe trắng 30 px. */
    static void packBoard(Path primary, Path secondary, Path out) throws IOException {
        java.awt.image.BufferedImage board = new java.awt.image.BufferedImage(BOARD_W, 2 * BOARD_H + BOARD_GAP, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = board.createGraphics();
        try {
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, board.getWidth(), board.getHeight());
            drawView(g, primary, 0);
            drawView(g, secondary, BOARD_H + BOARD_GAP);
        } finally {
            g.dispose();
        }
        Files.createDirectories(out.getParent());
        if (!javax.imageio.ImageIO.write(board, "png", out.toFile())) throw new IOException("Không ghi được PNG " + out);
    }

    private static void drawView(java.awt.Graphics2D g, Path file, int y) throws IOException {
        java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(file.toFile());
        if (im == null) throw new IOException("Không đọc được ảnh " + file.getFileName() + " (định dạng lạ)");
        int w = im.getWidth(), h = im.getHeight(), sx = 0, sy = 0, sw = w, sh = h;
        if ((long) w * BOARD_H > (long) h * BOARD_W) { sw = (int) Math.round(h * (double) BOARD_W / BOARD_H); sx = (w - sw) / 2; }
        else { sh = (int) Math.round(w * (double) BOARD_H / BOARD_W); sy = (h - sh) / 2; }
        g.drawImage(im, 0, y, BOARD_W, y + BOARD_H, sx, sy, sx + sw, sy + sh, null);
    }

    /** Câu dặn khi tạo trang phục từ ảnh chính (như OUTFIT_NOTE của Vidora). */
    static final String OUTFIT_NOTE = "IMPORTANT: The attached reference image shows this exact same character. Keep the face, facial features, "
            + "face shape, skin tone, hair and age identical to the reference image so it is clearly the same person. Only change the outfit, "
            + "pose and background as described above.";
    /** Câu dặn khi tạo ảnh chính theo ảnh mặt người dùng chọn (như FACE_NOTE của Vidora). */
    static final String FACE_NOTE = "IMPORTANT: Use the face from the attached reference image for this character: same facial features, face shape, "
            + "eyes, nose, mouth and skin tone. Follow the description above for everything else.";

    /** Câu dặn khi tạo bối cảnh từ ảnh bối cảnh gốc (vd LOC_05_DINER_DAY = sửa ánh sáng của LOC_05_DINER_NIGHT). */
    static final String SAME_SET_NOTE = "IMPORTANT: The attached reference image shows this exact same location. Edit that image: keep the camera "
            + "position, framing, layout, furniture, props and wall colours identical so it is clearly the same place. Only change the "
            + "lighting / time of day as described above. No people, no text.";

    /** Câu dặn khi có ảnh gốc: bối cảnh giữ nguyên căn phòng, nhân vật giữ khuôn mặt. */
    static String baseNote(ScriptReference r) {
        return r.getKind() == ScriptReference.Kind.LOCATION ? SAME_SET_NOTE : OUTFIT_NOTE;
    }

    /** Thêm câu dặn vào cuối prompt; trang phục mà prompt đã nói "same person / OUTFIT VARIANT" thì thôi. */
    static String withNote(String prompt, String note, boolean outfit) {
        String p = prompt == null ? "" : prompt.trim();
        if (outfit && p.matches("(?is).*(OUTFIT VARIANT|same (person|character)).*")) return p;
        return p + "\n\n" + note;
    }

    /**
     * PAM Seedance (18/12/2026): mã ảnh đầu vào nào chưa sẵn sàng thì trả câu báo (mã chờ), đủ cả thì null. Ảnh đầu vào phải có
     * trong dự án, đã có file và đã duyệt (không đang tạo lại / chờ duyệt), như ảnh gốc của trang phục.
     */
    String waitingInput(ScriptReference r, Map<String, ScriptReference> all) {
        for (String code : inputsOf(r, all.keySet())) {
            ScriptReference in = all.get(code);
            if (in == null) return "Không có ảnh đầu vào " + code + " trong dự án — nhập reference-prompts.xlsx của PAM hoặc thêm ảnh " + code;
            if (in.getImageStatus() == ImageStatus.FAILED && !baseReady(in)) {
                return "Ảnh đầu vào " + code + " tạo lỗi — bấm Tạo lại ở mã " + code;
            }
            if (!baseReady(in)) return "Chờ ảnh đầu vào " + code + " (đợt trước) được tạo và duyệt";
        }
        return null;
    }

    /**
     * Ảnh đầu vào chưa từng xếp hàng (NONE, chưa có ảnh dùng được) → tự xếp hàng tạo. 22/12/2026 dự án 277: bước trung gian PAM
     * (LOC-X.space / .primary / .secondary) không clip nào dùng nên "Tạo ảnh còn thiếu" bỏ qua → 218 ảnh góc quay chờ mãi.
     * Ảnh đầu vào tạo lỗi (FAILED) không tự gửi lại: báo để người dùng xem lỗi rồi bấm Tạo lại.
     */
    private void queueMissingInputs(ScriptReference r, Map<String, ScriptReference> all) {
        for (String code : inputsOf(r, all.keySet())) {
            ScriptReference in = all.get(code);
            if (in == null || in.getImageStatus() != ImageStatus.NONE || baseReady(in) || active.containsKey(in.getId())) continue;
            boolean board = isBoard(in, all.keySet());
            if (!board && !in.isPamPlan() && (in.getImagePrompt() == null || in.getImagePrompt().isBlank())) continue;
            if (references.moveImageIf(in.getId(), ImageStatus.NONE, ImageStatus.PENDING) > 0) {
                log.info("Tự xếp hàng ảnh đầu vào {} (cần cho {})", code, r.getCode());
            }
        }
    }

    /** File ảnh đầu vào theo đúng thứ tự (ảnh 1, ảnh 2…). */
    private List<Path> inputFiles(ScriptReference r) {
        List<Path> out = new ArrayList<>();
        for (String code : r.inputList()) {
            Path f = identityFile(r.getProjectId(), code);
            if (f == null) throw new IllegalStateException("Ảnh đầu vào " + code + " không còn file trên máy");
            out.add(f);
        }
        return out;
    }

    /** Ảnh mặt người dùng chọn cho ảnh chính (null nếu chưa chọn / file mất). */
    private Path faceFile(ScriptReference r) {
        if (r.getFaceFileId() == null) return null;
        try {
            Path path = fileLibrary.pathOf(fileLibrary.get(r.getFaceFileId())).toAbsolutePath();
            return Files.isRegularFile(path) ? path : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** File ảnh của mã gốc trên máy (cho Flow – cần file, không dùng URL). */
    private Path identityFile(Long projectId, String code) {
        ScriptReference base = references.findByProjectIdAndCode(projectId, code).orElse(null);
        if (base == null || base.getFileId() == null) return null;
        Path path = fileLibrary.pathOf(fileLibrary.get(base.getFileId())).toAbsolutePath();
        return Files.isRegularFile(path) ? path : null;
    }

    // ---------- duyệt ảnh ----------

    /** Thư mục ảnh tham chiếu của dự án: output/assets/&lt;thư mục dự án&gt;. */
    public Path refDir(ScriptProject p) {
        if (p.isFolderProject()) return ProjectFolderService.refDirOf(p); // dự án theo thư mục: <dự án>/Ảnh tham chiếu
        return fileLibrary.root().resolve("assets").resolve(p.getFolder());
    }

    /** Ảnh AI chờ duyệt: dự án theo thư mục → &lt;dự án&gt;/Ảnh chờ duyệt, còn lại output/assets/&lt;dự án&gt;/_cho-duyet. */
    public Path pendingDir(ScriptProject p) {
        if (p.isFolderProject()) return ProjectFolderService.pendingDirOf(p);
        return refDir(p).resolve(REVIEW_DIR);
    }

    /**
     * Duyệt ảnh chờ duyệt của mã: đổi tên thành &lt;thư mục ảnh tham chiếu&gt;/&lt;MÃ&gt;.&lt;đuôi&gt; (tạo thư mục nếu chưa có),
     * ảnh cũ của mã (và file khác đang trùng tên) chuyển vào _cu/, gán ảnh cho mã. Việc đẩy Virtual Portrait do bộ chạy video làm khi gửi clip.
     */
    public synchronized void approve(Long refId) throws IOException {
        ScriptReference r = references.findById(refId).orElseThrow();
        if (r.getImageStatus() != ImageStatus.REVIEW || r.getPendingFileId() == null) {
            throw new IllegalStateException("Mã " + r.getCode() + " không có ảnh chờ duyệt");
        }
        ScriptProject project = projects.findById(r.getProjectId()).orElseThrow();
        GeneratedFile f = fileLibrary.get(r.getPendingFileId());
        if (!Files.isRegularFile(fileLibrary.pathOf(f))) {
            update(refId, x -> {
                x.setPendingFileId(null);
                x.setImageStatus(ImageStatus.NONE);
                x.setImageError("Ảnh chờ duyệt không còn trên máy – bấm Tạo lại");
            });
            throw new IllegalStateException("Ảnh chờ duyệt của " + r.getCode() + " không còn trên máy – tạo lại ảnh");
        }
        Path dir = refDir(project);
        Files.createDirectories(dir);
        // Ảnh cũ của mã nằm ngay trong thư mục tham chiếu → cất vào _cu/
        if (r.getFileId() != null && !r.getFileId().equals(f.getId())) {
            GeneratedFile old = fileLibrary.existing(List.of(r.getFileId())).stream().findFirst().orElse(null);
            if (old != null && Files.isRegularFile(fileLibrary.pathOf(old))
                    && dir.toAbsolutePath().normalize().equals(fileLibrary.pathOf(old).getParent())) {
                archive(old, dir, r.getCode());
            }
        }
        Path target = dir.resolve(r.getCode() + "." + ext(fileLibrary.pathOf(f)));
        if (Files.exists(target)) { // file khác đang chiếm tên MÃ.đuôi
            GeneratedFile holder = fileLibrary.findByPath(target).orElse(null);
            if (holder != null) archive(holder, dir, r.getCode());
            else Files.move(target, unique(dir.resolve(ARCHIVE_DIR), r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), ext(target)));
        }
        fileLibrary.move(f, target);
        update(refId, x -> {
            x.setFileId(f.getId());
            x.setPendingFileId(null);
            x.setImageStatus(ImageStatus.SUCCEEDED);
            x.setImageError(null);
            x.setBlockedReason(null);
        });
        log.info("Approved reference image {} -> {}", r.getCode(), target);
        queueBoard(r);
        if ("FOLDER".equals(project.getRefSaveMode()) && project.getRefSaveDir() != null) {
            try {
                Path copy = copyToUserFolder(project, r, target);
                log.info("Copied approved image {} -> {}", r.getCode(), copy);
            } catch (Exception e) {
                String msg = "Đã duyệt nhưng không chép được vào " + project.getRefSaveDir() + ": " + e.getMessage();
                update(refId, x -> x.setImageError(msg));
                throw new IllegalStateException(msg);
            }
        }
    }

    /** Tên thư mục con theo loại mã (giống cấu trúc “Anh REF” người dùng hay dùng). */
    public static String kindFolder(ScriptReference.Kind k) {
        return switch (k) {
            case CHARACTER -> "NHAN VAT";
            case LOCATION -> "BOI CANH";
            case PROP -> "DAO CU";
            default -> "KHAC";
        };
    }

    /** Chép ảnh đã duyệt vào &lt;thư mục riêng&gt;/&lt;loại&gt;/&lt;MÃ&gt;.&lt;đuôi&gt; (tự tạo thư mục); file cũ trùng tên chuyển vào _cu/. */
    private Path copyToUserFolder(ScriptProject project, ScriptReference r, Path source) throws IOException {
        Path base = Path.of(project.getRefSaveDir());
        // Dự án khác cũng lưu vào thư mục này → tách thư mục con theo tên dự án để ảnh trùng mã không đè lên nhau
        Path norm = base.toAbsolutePath().normalize();
        boolean shared = projects.findAll().stream().anyMatch(o -> !o.getId().equals(project.getId()) && o.getRefSaveDir() != null
                && "FOLDER".equals(o.getRefSaveMode()) && Path.of(o.getRefSaveDir()).toAbsolutePath().normalize().equals(norm));
        if (shared) base = base.resolve(safeName(project.getName()));
        Path dir = base.resolve(kindFolder(r.getKind()));
        Files.createDirectories(dir);
        Path target = dir.resolve(source.getFileName().toString());
        if (Files.exists(target)) {
            Files.move(target, unique(dir.resolve(ARCHIVE_DIR), r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), ext(target)));
        }
        Files.copy(source, target);
        return target;
    }

    static String safeName(String s) {
        String n = s == null ? "" : s.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return n.isEmpty() ? "du-an" : n.length() > 80 ? n.substring(0, 80) : n;
    }

    /** Bỏ ảnh chờ duyệt (xoá file); mã giữ ảnh cũ nếu có. */
    public synchronized void reject(Long refId) {
        ScriptReference r = references.findById(refId).orElseThrow();
        if (r.getImageStatus() != ImageStatus.REVIEW) throw new IllegalStateException("Mã " + r.getCode() + " không có ảnh chờ duyệt");
        Long pending = r.getPendingFileId();
        update(refId, x -> {
            x.setPendingFileId(null);
            x.setImageStatus(ImageStatus.NONE);
            x.setImageError(null);
        });
        if (pending != null) deleteFileQuietly(pending);
    }

    /** Xoá ảnh chờ duyệt của mã trước khi tạo lại (không lưu entity – người gọi lưu). */
    public void discardPending(ScriptReference r) {
        if (r.getPendingFileId() != null) {
            deleteFileQuietly(r.getPendingFileId());
            r.setPendingFileId(null);
        }
    }

    private void archive(GeneratedFile f, Path dir, String code) throws IOException {
        Path p = fileLibrary.pathOf(f);
        fileLibrary.move(f, unique(dir.resolve(ARCHIVE_DIR), code + "_" + java.time.LocalDateTime.now().format(STAMP), ext(p)));
    }

    private void deleteFileQuietly(Long fileId) {
        try {
            GeneratedFile f = fileLibrary.existing(List.of(fileId)).stream().findFirst().orElse(null);
            if (f != null && fileLibrary.outsideOutput(f)) {
                // Ảnh trong thư mục dự án của người dùng: không xoá, cất vào _bo/ bên cạnh
                Path p = fileLibrary.pathOf(f);
                if (Files.isRegularFile(p)) {
                    String n = p.getFileName().toString();
                    String base = n.contains(".") ? n.substring(0, n.lastIndexOf('.')) : n;
                    Files.move(p, unique(p.getParent().resolve("_bo"), base, ext(p)));
                }
            }
            fileLibrary.delete(fileId);

        } catch (Exception e) {
            log.warn("Cannot delete pending image {}: {}", fileId, e.getMessage());
        }
    }

    private static String ext(Path p) {
        String n = p.getFileName().toString();
        int i = n.lastIndexOf('.');
        return i < 0 ? "jpeg" : n.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    private static Path unique(Path dir, String base, String ext) throws IOException {
        Files.createDirectories(dir);
        Path t = dir.resolve(base + "." + ext);
        for (int v = 2; Files.exists(t); v++) t = dir.resolve(base + "_" + v + "." + ext);
        return t;
    }

    /** Ảnh gốc đã duyệt và còn dùng được (file trên máy hoặc URL ModelArk còn hạn). */
    private boolean baseReady(ScriptReference base) {
        // 07/12/2026: ảnh gốc đang tạo lại / chờ duyệt bản mới thì chưa sẵn sàng, dù còn file cũ (biến thể sẽ lấy mặt cũ, lệch mặt mới)
        ImageStatus st = base.getImageStatus();
        if (st == ImageStatus.PENDING || st == ImageStatus.GENERATING || st == ImageStatus.REVIEW) return false;
        return base.getFileId() != null && (identityFile(base.getProjectId(), base.getCode()) != null
                || identityImage(base.getProjectId(), base.getCode()) != null);
    }

    /** Ảnh của mã gốc: URL gốc còn hạn (đầu ra tin cậy của ModelArk) hoặc file trên máy. */
    private String identityImage(Long projectId, String code) {
        ScriptReference base = references.findByProjectIdAndCode(projectId, code).orElse(null);
        if (base == null || base.getFileId() == null || !videoRunner.fileUsable(base.getFileId())) return null;
        GeneratedFile f = fileLibrary.get(base.getFileId());
        if (f.isSourceUrlValid()) return f.getSourceUrl();
        Path path = fileLibrary.pathOf(f);
        return Files.isRegularFile(path) ? path.toString() : null;
    }


    /** Xoá số lần "Google chặn tạm" liền nhau của mã (người dùng bấm Tạo lại). */
    public void resetBusy(Long refId) {
        if (refId != null) busyCount.remove(refId);
    }

    private void handleError(Long refId, ScriptProject project, Exception e) {
        String msg = GlobalExceptionHandler.describe(e);
        boolean busy = e instanceof ark.integration.flow.FlowException bfe && bfe.kind() == ark.integration.flow.FlowErrors.Kind.BUSY;
        // chuỗi "chặn tạm liền nhau" đứt khi gặp lỗi khác (trừ bị ngắt) → lần chặn sau đếm lại từ 1
        if (!busy && !(e instanceof InterruptedException)) busyCount.remove(refId);
        log.warn("Reference image {} error: {}", refId, msg);
        int max = project == null ? 3 : project.getMaxAttempts();
        if (e instanceof InterruptedException) {
            Thread.currentThread().interrupt();
            update(refId, x -> x.setImageStatus(ImageStatus.PENDING));
            return;
        }
        if (e instanceof ark.service.veo.VeoGaveUp) { // hết tài khoản Google
            fail(refId, msg);
            return;
        }
        if (e instanceof ark.integration.flow.FlowException fe) {
            ark.integration.flow.FlowErrors.Explanation x = ark.integration.flow.FlowErrors.explain(fe);
            String why = "Google Flow: " + x.title() + (x.hint().isEmpty() ? "" : " – " + x.hint()) + " (" + fe.getMessage() + ")";
            if (fe.kind() == ark.integration.flow.FlowErrors.Kind.BUSY) {
                // Google chặn tạm vì gửi dồn dập (THROTTLED / UNUSUAL_ACTIVITY…): không tính vào số lần thử thật, tạm ngưng gửi
                // ảnh mới của dự án (nghỉ tăng dần, hạ còn THROTTLED_PARALLEL ảnh cùng lúc) rồi tự tạo lại.
                // Có trần MAX_BUSY_RETRIES: trước đây không trần → một mã lặp mãi mỗi ~55s (09/12/2026, CHAR-ELEANOR-1 40 lần / 37 phút).
                int n = busyCount.merge(refId, 1, Integer::sum);
                long wait = BUSY_COOLDOWN_SECONDS;
                if (project != null) {
                    // một đợt (nhiều ảnh song song cùng bị chặn trong lúc dự án đang nghỉ) chỉ tính một lần: trước đây 20 ảnh hỏng cùng
                    // giây đẩy chuỗi lên 20 → nghỉ thẳng 300s ngay lần đầu
                    Instant now0 = Instant.now(), cd0 = cooldown.get(project.getId());
                    int streak = cd0 != null && cd0.isAfter(now0)
                            ? projectBusy.getOrDefault(project.getId(), 1)
                            : projectBusy.merge(project.getId(), 1, Integer::sum);
                    rampLimit.put(project.getId(), THROTTLED_PARALLEL);
                    wait = Math.min(BUSY_COOLDOWN_MAX_SECONDS, BUSY_COOLDOWN_SECONDS << Math.min(4, streak - 1));
                    Instant until = Instant.now().plusSeconds(wait);
                    cooldown.merge(project.getId(), until, (a, b) -> a.isAfter(b) ? a : b);
                }
                if (n >= MAX_BUSY_RETRIES) {
                    busyCount.remove(refId);
                    fail(refId, "Google chặn tạm " + n + " lần liền (" + fe.code() + ") – nghỉ vài phút, hạ Chạy song song / thêm tài khoản Google rồi bấm Tạo lại");
                    return;
                }
                long w = wait;
                update(refId, r -> {
                    r.setImageStatus(ImageStatus.PENDING);
                    r.setImageError("Google đang chặn tạm vì gửi dồn dập – tự tạo lại sau " + w + "s (lần " + n + "/" + MAX_BUSY_RETRIES
                            + ", tạm gửi tối đa " + THROTTLED_PARALLEL + " ảnh cùng lúc)");
                });
                return;
            }
            if (fe.retryable()) retryOrFail(refId, max, why);
            else fail(refId, why);
            return;
        }
        if (e instanceof ArkException ae) {
            String code = ae.code() == null ? "" : ae.code().toLowerCase(Locale.ROOT);
            if (ae.status() == 429 || code.contains("ratelimit") || code.contains("quota") || code.contains("overload")) {
                if (project != null) cooldown.put(project.getId(), Instant.now().plusSeconds(COOLDOWN_SECONDS));
                update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("BytePlus giới hạn tốc độ (429) – chờ " + COOLDOWN_SECONDS + "s rồi tạo lại");
                });
                return;
            }
            if (code.contains("modelnotopen") || ae.status() == 401 || ae.status() == 403) {
                // Lỗi tài khoản: các mã khác cũng sẽ lỗi y hệt → dừng cả hàng đợi ảnh của dự án
                String why = code.contains("modelnotopen") && project != null
                        ? ClipErrorPolicy.modelNotOpen(model(project).id(), "ảnh") : "Lỗi tài khoản / quyền: " + msg;
                fail(refId, why);
                if (project != null) {
                    for (ScriptReference other : references.findByProjectIdOrderByKindAscCodeAsc(project.getId())) {
                        if (other.getImageStatus() == ImageStatus.PENDING) {
                            update(other.getId(), x -> {
                                x.setImageStatus(ImageStatus.NONE);
                                x.setImageError("Đã dừng hàng đợi: " + why);
                            });
                        }
                    }
                }
                return;
            }
            if (ae.status() >= 500) {
                retryOrFail(refId, max, msg);
                return;
            }
            fail(refId, msg + (code.contains("sensitive") || code.contains("risk") ? " → sửa prompt rồi tạo lại" : ""));
            return;
        }
        if (e instanceof ark.integration.oneroute.OneRouteException oe) {
            if (oe.status() == 429) { // hết hạn mức đồng thời: chưa tạo ảnh → chờ rồi tạo lại, không tính lần thử
                long wait = oe.retryAfterSeconds() != null ? Math.max(10, oe.retryAfterSeconds()) : COOLDOWN_SECONDS;
                if (project != null) cooldown.put(project.getId(), Instant.now().plusSeconds(wait));
                update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("1Route đang đủ việc (429) – chờ " + wait + "s rồi tạo lại");
                });
                return;
            }
            if (oe.quota()) {
                // 23/12/2026: gửi ~50 ảnh cùng lúc → 30 job "insufficient balance" trong 2 phút rồi ảnh lại ra bình thường (1Route giữ
                // tiền trước cho từng job). Job lỗi không tính tiền → cả dự án nghỉ 90s rồi thử lại, hết lần thử mới báo lỗi.
                if (project != null) cooldown.merge(project.getId(), Instant.now().plusSeconds(90), (a, b) -> a.isAfter(b) ? a : b);
                retryOrFail(refId, max, "1Route báo không đủ số dư (có thể do nhiều ảnh cùng giữ tiền một lúc) – nghỉ 90s; "
                        + "hết lần thử thì nạp thêm hoặc giảm Luồng tạo ảnh");
                return;
            }
            if (oe.status() >= 500) { // 5xx / 524 Cloudflare: 1Route quá tải tạm thời → thử lại
                if (project != null) cooldown.merge(project.getId(), Instant.now().plusSeconds(60), (a, b) -> a.isAfter(b) ? a : b);
                retryOrFail(refId, max, "1Route quá tải (" + oe.getMessage() + ") – nghỉ 60s rồi thử lại; hay bị thì giảm Luồng tạo ảnh");
                return;
            }
            if (oe.status() == 422 && !oe.moderation()) {
                // job chạy xong nhưng lỗi phía 1Route (Upstream image request failed / GPT trả chữ thay vì ảnh) – không tính tiền → thử lại
                retryOrFail(refId, max, oe.getMessage());
                return;
            }
            fail(refId, "1Route: " + oe.getMessage() + (oe.status() == 401 || oe.status() == 403
                    ? " – kiểm tra key ảnh 1Route ở Tài khoản Seedance › 1Route"
                    : oe.moderation() ? " → OpenAI từ chối prompt này (invalid_prompt): sửa / rút gọn prompt rồi tạo lại,"
                            + " hoặc đổi nguồn ảnh sang BytePlus / 888API" : ""));
            return;
        }
        if (e instanceof ark.integration.api888.Api888Exception ae) {
            if (ae.status() == 429) { // gửi quá nhanh: chưa tạo ảnh → chờ rồi tự tạo lại, không tính lần thử
                long wait = ae.retryAfterSeconds() != null ? Math.max(10, ae.retryAfterSeconds()) : COOLDOWN_SECONDS;
                if (project != null) {
                    cooldown.put(project.getId(), Instant.now().plusSeconds(wait));
                    // hết nghỉ thì không dồn lại đủ Chạy song song: từ THROTTLED_PARALLEL, mỗi ảnh tạo được +1 (như Google Flow)
                    rampLimit.put(project.getId(), THROTTLED_PARALLEL);
                }
                update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("888API báo gửi quá nhanh (429) – chờ " + wait + "s rồi tạo lại");
                });
                return;
            }
            if (Api888Service.TASK_EXPIRED.equals(ae.code())) { // task hết hạn trong hàng chờ 888API: chưa tạo ảnh → tự gửi lại
                if (project != null) cooldown.merge(project.getId(), Instant.now().plusSeconds(30), (a, b) -> a.isAfter(b) ? a : b);
                update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("888API xếp hàng quá 15 phút, huỷ trước khi chạy (chưa tạo ảnh) – tự gửi lại");
                });
                return;
            }
            if (guardrail(ae)) { // 22/12/2026: GPT Image chặn nhầm prompt bình thường (LOC-LINDEN-LIVING-ROOM.space) – lần sau thường qua
                String m = "GPT Image chặn nhầm prompt (bộ lọc an toàn của OpenAI, tự ghi “please retry”)";
                update(refId, x -> {
                    int n = x.getImageAttempt() + 1;
                    x.setImageAttempt(n);
                    if (n < max) {
                        x.setImageStatus(ImageStatus.PENDING);
                        x.setImageError(m + " – tự thử lại (lần " + n + "/" + max + ")");
                    } else {
                        x.setImageStatus(ImageStatus.FAILED);
                        x.setImageError(m + " – đã thử " + max + " lần: sửa bớt chữ dễ bị hiểu nhầm trong prompt (khoá, chốt, ẩn, máu, vũ khí…) "
                                + "hoặc đổi model ảnh (Gemini / Seedream) rồi bấm Tạo lại");
                    }
                });
                return;
            }
            // Tạo ảnh 888API tính tiền và có thể đã tạo dù báo lỗi (5xx / hết giờ) → không tự gửi lại, để người dùng bấm Tạo lại
            fail(refId, "888API: " + ae.getMessage() + (ae.status() == 401 || ae.status() == 402 || ae.status() == 403
                    ? " – kiểm tra key / số dư ở Cài đặt › 888API" : ae.status() >= 500 ? " – có thể đã tạo, kiểm tra lịch sử 888API rồi bấm Tạo lại" : ""));
            return;
        }
        if (e instanceof IllegalArgumentException || e instanceof IllegalStateException) {
            fail(refId, msg);
            return;
        }
        // Lỗi mạng (18/12/2026: 888API quá tải gửi GOAWAY / ngắt bắt tay, VPN bật tắt làm đứt kết nối): trước đây thử lại ngay → 3 lần thử
        // cháy trong vài giây. Giờ cả dự án nghỉ NETWORK_PAUSE_SECONDS rồi mới gửi tiếp; lỗi chắc chắn chưa tới máy chủ (không nối được,
        // bắt tay hỏng, bị chặn cổng) thì chưa tạo ảnh, chưa tốn tiền → không tính lần thử.
        Network net = network(e);
        if (net != Network.NONE) {
            if (project != null) cooldown.merge(project.getId(), Instant.now().plusSeconds(NETWORK_PAUSE_SECONDS), (a, b) -> a.isAfter(b) ? a : b);
            if (net == Network.NOT_SENT) {
                update(refId, x -> {
                    x.setImageStatus(ImageStatus.PENDING);
                    x.setImageError("Mạng / 888API chưa nhận yêu cầu (" + msg + ") – nghỉ " + NETWORK_PAUSE_SECONDS + "s rồi tự gửi lại, không tính lần thử");
                });
                return;
            }
        }
        retryOrFail(refId, max, msg);
    }

    static final long NETWORK_PAUSE_SECONDS = 30;

    enum Network { NONE, NOT_SENT, MAYBE_SENT }

    /** Lỗi mạng: NOT_SENT = yêu cầu chưa tới máy chủ (an toàn gửi lại); MAYBE_SENT = đứt giữa chừng (có thể đã tạo); NONE = không phải lỗi mạng. */
    static Network network(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String m = String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT);
            if (t instanceof java.net.ConnectException || t instanceof java.net.http.HttpConnectTimeoutException
                    || t instanceof java.net.UnknownHostException || t instanceof javax.net.ssl.SSLHandshakeException
                    || m.contains("terminated the handshake") || m.contains("permission denied") || m.contains("connection refused"))
                return Network.NOT_SENT;
            if (m.contains("goaway") || m.contains("connection reset") || m.contains("broken pipe") || t instanceof java.io.EOFException
                    || t instanceof java.net.SocketException || t instanceof java.net.http.HttpTimeoutException)
                return Network.MAYBE_SENT;
        }
        return Network.NONE;
    }

    /** Bộ lọc an toàn của model chặn prompt (OpenAI "may violate our guardrails" / "safety system"): không ổn định, thử lại thường qua. */
    static boolean guardrail(ark.integration.api888.Api888Exception e) {
        if (e.status() != 400 && e.status() != 422) return false;
        String m = String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.ROOT);
        return m.contains("guardrail") || m.contains("safety system") || m.contains("content policy") || m.contains("moderation");
    }

    private void retryOrFail(Long refId, int max, String msg) {
        update(refId, x -> {
            int n = x.getImageAttempt() + 1;
            x.setImageAttempt(n);
            if (n < max) {
                x.setImageStatus(ImageStatus.PENDING);
                x.setImageError("Lỗi tạm thời (lần " + n + "/" + max + "), sẽ thử lại: " + msg);
            } else {
                x.setImageStatus(ImageStatus.FAILED);
                x.setImageError("Hết " + max + " lần thử: " + msg);
            }
        });
    }

    private void fail(Long refId, String msg) {
        update(refId, x -> {
            x.setImageStatus(ImageStatus.FAILED);
            x.setImageError(msg);
        });
    }

    private synchronized void update(Long id, Consumer<ScriptReference> change) {
        references.findById(id).ifPresent(r -> {
            change.accept(r);
            if (r.getImageError() != null && r.getImageError().length() > 2000) r.setImageError(r.getImageError().substring(0, 2000));
            references.save(r);
        });
    }

    private static void deleteQuietly(Path dir) {
        try (var s = Files.walk(dir)) {
            s.sorted(java.util.Comparator.reverseOrder()).forEach(x -> x.toFile().delete());
        } catch (IOException ignored) {
            // thư mục tạm
        }
    }

    /** Có ảnh đang chờ / đang tạo / chờ duyệt trong dự án (bộ chạy video không tạm dừng dự án khi còn ảnh này). */
    public boolean hasPendingImages(Long projectId) {
        return references.countByProjectIdAndImageStatusIn(projectId, Set.of(ImageStatus.PENDING, ImageStatus.GENERATING, ImageStatus.REVIEW)) > 0;
    }

    @PreDestroy
    void shutdown() {
        pool.shutdownNow();
    }
}
