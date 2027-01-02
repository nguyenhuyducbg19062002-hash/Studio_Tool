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
 * <li>429 / chưa nối được mạng: chờ rồi gửi; 5xx / đứt giữa chừng: không chắc đã tạo → FAILED, không tự gửi lại; nội dung bị từ chối / sai tham số: FAILED.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScriptImageRunner implements ark.service.access.BackgroundWork {
    public static final String DEFAULT_IMAGE_MODEL = "seedream-5-0-260128";
    static final long COOLDOWN_SECONDS = 60;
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
    static final java.time.format.DateTimeFormatter STAMP = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final Config config;
    final ScriptProjectRepository projects;
    final ScriptReferenceRepository references;
    final FileLibraryService fileLibrary;
    private final ScriptRunner videoRunner;
    private final ark.service.veo.VeoImageMaker veoImages;
    private final Api888Service api888;
    private final ark.service.oneroute.OneRouteService oneroute;
    private final ark.service.vipprompt.VippromptService vipprompt;
    private final ark.service.access.WorkGate gate;

    private final ExecutorService pool = Executors.newCachedThreadPool(); // giới hạn bằng "song song" của dự án
    /** refId → projectId đang tạo trong tiến trình này. */
    final Map<Long, Long> active = new ConcurrentHashMap<>();
    private final Map<Long, String> lastLog = new ConcurrentHashMap<>();

    // các phần tách riêng (25/12/2026)
    private final ImageErrorPolicy errors = new ImageErrorPolicy(this);
    private final PamBoardMaker boards = new PamBoardMaker(this);
    private final ReferenceFiles files = new ReferenceFiles(this);
    final Map<Long, Instant> cooldown = new ConcurrentHashMap<>();
    /** refId → số lần Google chặn tạm liên tiếp (không tính vào số lần thử thật). */
    final Map<Long, Integer> busyCount = new ConcurrentHashMap<>();
    /** projectId → số lần Google chặn tạm liên tiếp của dự án (để nghỉ tăng dần và hạ số ảnh gửi cùng lúc). */
    final Map<Long, Integer> projectBusy = new ConcurrentHashMap<>();
    /**
     * projectId → số ảnh được gửi cùng lúc sau một lần bị chặn: từ THROTTLED_PARALLEL, mỗi ảnh tạo được +1 tới Chạy song song.
     * (10/12/2026, IDEA 40: 20 ảnh song song / 1 tài khoản → bị chặn → nghỉ 5 phút → 1 ảnh tạo được là nhảy lại 20 → bị chặn tiếp.)
     */
    final Map<Long, Integer> rampLimit = new ConcurrentHashMap<>();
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
        for (ScriptReference r : references.findByImageStatus(ImageStatus.GENERATING)) {
            if (r.getSendingAt() == null) continue; // app chết đúng lúc chờ ảnh: có thể đã trả tiền → không tự tạo lại
            update(r.getId(), x -> {
                x.setImageStatus(ImageStatus.FAILED);
                x.setImageError(ark.service.access.SubmitUncertain.image("nhà cung cấp", "").getMessage());
            });
        }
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
        Models.ImageModel mvp = ark.service.vipprompt.VippromptCatalog.appImageModel(id);
        if (mvp != null) return mvp;
        return Models.image(DEFAULT_IMAGE_MODEL);
    }

    @Scheduled(fixedDelay = 1500, initialDelay = 6000)
    public synchronized void dispatch() {
        if (!gate.running()) return;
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
        if (running >= limit) return; // đủ luồng: khỏi tải lại mọi ảnh của dự án mỗi 1,5 giây
        Map<String, ScriptReference> all = references.findByProjectIdOrderByKindAscCodeAsc(projectId).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        // Ảnh gốc trước, rồi theo loại / mã; mã có ảnh đầu vào (PAM Seedance) sau cùng
        List<ScriptReference> ordered = new ArrayList<>(queue);
        ordered.sort((a, b) -> Boolean.compare(a.getIdentityCode() != null || !a.inputList().isEmpty(), b.getIdentityCode() != null || !b.inputList().isEmpty()));
        // 888API (21/12/2026): gửi dồn vài chục ảnh trong một giây → nginx 429 Too Many Requests / image_queue_busy cho cả loạt,
        // nghỉ 60s rồi lại dồn → 429 tiếp (8 phút không ra ảnh nào). Mỗi nhịp 1,5s chỉ gửi thêm API888_STARTS_PER_TICK ảnh.
        int starts = !p.isVeo() && Api888Service.isImageModel(model(p).id()) ? API888_STARTS_PER_TICK : Integer.MAX_VALUE;
        for (ScriptReference r : ordered) {
            if (running >= limit || starts <= 0) return;
            if (active.containsKey(r.getId())) continue;
            if (!r.inputList().isEmpty() || PamBoardMaker.isBoard(r, all.keySet())) { // PAM Seedance: tạo theo đợt, chờ mọi ảnh đầu vào đã có và đã duyệt
                String wait = boards.waitingInput(r, all);
                if (wait != null) {
                    boards.queueMissingInputs(r, all);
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
        // Mọi vòng chờ của các nguồn ảnh đều báo tiến độ qua đây → app dừng việc nền thì thoát ở lần báo kế tiếp (job đã gửi được
        // nhớ trong remoteJob nên lần sau theo dõi tiếp)
        Consumer<String> say = m -> {
            gate.checkQuiet();
            lastLog.put(refId, m);
        };
        ScriptProject project = null;
        try {
            ScriptReference r = references.findById(refId).orElseThrow();
            project = projects.findById(r.getProjectId()).orElseThrow();
            Map<String, ScriptReference> sib = references.findByProjectIdOrderByKindAscCodeAsc(r.getProjectId()).stream()
                    .collect(Collectors.toMap(ScriptReference::getCode, x -> x, (a, b) -> a));
            if (PamBoardMaker.isBoard(r, sib.keySet())) { // bảng bối cảnh PAM: ghép bằng máy từ góc chính + góc phụ, không tạo AI
                String wait = boards.waitingInput(r, sib);
                if (wait != null) {
                    update(refId, x -> { x.setImageStatus(ImageStatus.PENDING); x.setImageError(wait); });
                    return;
                }
                boards.makeBoard(r, project, say);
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
                String wait = boards.waitingInput(r, all);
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
            if (Api888Service.isImageModel(model(project).id()) || ark.service.oneroute.OneRouteService.isImageModel(model(project).id())
                    || ark.service.vipprompt.VippromptCatalog.isImageModel(model(project).id())) {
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
                out = makeWithBytePlus(refId, p, tmp, say);
                SavedOutput first = out.get(0);
                Path dir = pendingDir(project);
                Path target = ReferenceFiles.unique(dir, r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), ReferenceFiles.ext(first.file()));
                Files.move(first.file(), target, StandardCopyOption.REPLACE_EXISTING);
                GeneratedFile f = fileLibrary.recordFor(project.getId(), new SavedOutput(target, first.sourceUrl()), p.model.id(), p.prompt, null);
                Long oldPending = r.getPendingFileId();
                update(refId, x -> {
                    x.setPendingFileId(f.getId());
                    x.setImageStatus(ImageStatus.REVIEW);
                    x.setImageError(null);
                });
                if (oldPending != null && !oldPending.equals(f.getId())) files.deleteFileQuietly(oldPending);
                lastLog.put(refId, "Đã tạo ảnh " + target.getFileName() + " – chờ duyệt");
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
                ReferenceFiles.deleteQuietly(tmp);
            }
        } catch (Exception e) {
            errors.handleError(refId, project, e);
        } finally {
            active.remove(refId);
            lastLog.remove(refId);
        }
    }

    /** Nguồn ảnh trả ảnh ngay, không có mã việc để hỏi lại: lúc tắt app phải chờ nó xong, chết giữa chừng thì lần sau không tự tạo lại. */
    private <T> T send(Long refId, java.util.concurrent.Callable<T> make) throws Exception {
        return gate.send(() -> {
            update(refId, x -> x.setSendingAt(Instant.now()));
            T done;
            try {
                done = make.call();
            } catch (ark.service.access.SubmitUncertain e) {
                throw e; // giữ dấu
            } catch (Exception e) {
                update(refId, x -> x.setSendingAt(null));
                throw e;
            }
            update(refId, x -> x.setSendingAt(null));
            return done;
        });
    }

    /** Ảnh BytePlus: nhớ link ngay khi tạo xong để tải hỏng thì lần sau chỉ tải lại. */
    private List<SavedOutput> makeWithBytePlus(Long refId, ImageGenerator.Params p, Path tmp, Consumer<String> say) throws Exception {
        ArkClient client = ArkClient.from(config);
        ImageJobMemo memo = memo(refId);
        String fp = ImageJobMemo.fingerprint(p.model.id(), p.prompt + "\n" + String.join("\n", p.refs), p.size, List.of());
        String url = memo.payload("bp-url", fp);
        List<SavedOutput> out;
        if (url != null) {
            say.accept("Ảnh đã tạo từ lần trước – chỉ tải về, không tạo lại…");
            try {
                out = ImageGenerator.save(client, p, Map.of("data", List.of(Map.of("url", url))), tmp, say);
            } catch (ark.integration.byteplus.LinkExpired e) {
                memo.forget();
                throw new IllegalStateException("Ảnh đã tạo nhưng link tải đã hết hạn trước khi lấy về – bấm “Tạo lại” để tạo ảnh mới (tính tiền lại)", e);
            }
        } else {
            out = send(refId, () -> {
                Map<String, Object> made;
                try {
                    made = ImageGenerator.request(client, p, say);
                } catch (java.io.IOException e) {
                    if (!ark.service.access.SubmitUncertain.unclear(e)) throw e;
                    throw ark.service.access.SubmitUncertain.image("BytePlus", e);
                }
                String link = ark.integration.byteplus.Json.str(made, "data", 0, "url");
                if (link == null && ark.integration.byteplus.Json.str(made, "data", 0, "b64_json") == null) {
                    ark.integration.SubmitRefused.check("BytePlus", made);
                    throw ark.service.access.SubmitUncertain.image("BytePlus", "trả lời không có ảnh");
                }
                if (link != null) memo.remember("bp-url", fp, link);
                return ImageGenerator.save(client, p, made, tmp, say);
            });
        }
        memo.forget();
        return out;
    }

    private ImageJobMemo memo(Long refId) {
        return new ImageJobMemo() { // nhớ việc đã gửi vào DB: thử lại thì theo dõi / tải tiếp, không tính tiền 2 lần
            public String get() { return references.findById(refId).map(ScriptReference::getRemoteJob).orElse(null); }
            public void set(String v) { update(refId, x -> x.setRemoteJob(v)); }
        };
    }

    @Override
    public int activeWork() {
        return active.size();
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
        Path target = ReferenceFiles.unique(pendingDir(project), r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), "jpg");
        String text = prompt;
        veoImages.make(project, text, refs, target, say, make -> send(refId, make), memo(refId));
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
        Path target = ReferenceFiles.unique(pendingDir(project), r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), "png");
        Long refId = r.getId();
        ImageJobMemo memo = memo(refId);
        if (ark.service.vipprompt.VippromptCatalog.isImageModel(m.id())) vipprompt.makeImage(m.id(), prompt, "16:9", level, refs, target, say, memo);
        else if (ark.service.oneroute.OneRouteService.isImageModel(m.id())) oneroute.makeImage(m.id(), prompt, "16:9", level, refs, target, say, memo);
        else api888.makeImage(m.id(), prompt, "16:9", level, refs, target, say, memo);
        String real = ReferenceFiles.imageExt(target); // 888API có thể trả JPEG / WebP dù đặt tên .png
        if (!"png".equals(real)) {
            Path fixed = ReferenceFiles.unique(target.getParent(), target.getFileName().toString().replaceAll("\\.png$", ""), real);
            Files.move(target, fixed, StandardCopyOption.REPLACE_EXISTING);
            target = fixed;
        }
        toReview(r, project, target, m.id(), say);
    }


    /** Ảnh vừa tạo → ghi vào thư viện, gán làm ảnh chờ duyệt của mã (xoá ảnh chờ duyệt cũ), dự án bật tự duyệt thì duyệt luôn. */
    void toReview(ScriptReference r, ScriptProject project, Path target, String modelLabel, Consumer<String> say) {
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
        if (oldPending != null && !oldPending.equals(f.getId())) files.deleteFileQuietly(oldPending);
        lastLog.put(refId, "Đã tạo ảnh " + target.getFileName() + " – chờ duyệt");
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
    Path identityFile(Long projectId, String code) {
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
                files.archive(old, dir, r.getCode());
            }
        }
        Path target = dir.resolve(r.getCode() + "." + ReferenceFiles.ext(fileLibrary.pathOf(f)));
        if (Files.exists(target)) { // file khác đang chiếm tên MÃ.đuôi
            GeneratedFile holder = fileLibrary.findByPath(target).orElse(null);
            if (holder != null) files.archive(holder, dir, r.getCode());
            else Files.move(target, ReferenceFiles.unique(dir.resolve(ARCHIVE_DIR), r.getCode() + "_" + java.time.LocalDateTime.now().format(STAMP), ReferenceFiles.ext(target)));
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
        boards.queueBoard(r);
        if ("FOLDER".equals(project.getRefSaveMode()) && project.getRefSaveDir() != null) {
            try {
                Path copy = files.copyToUserFolder(project, r, target);
                log.info("Copied approved image {} -> {}", r.getCode(), copy);
            } catch (Exception e) {
                String msg = "Đã duyệt nhưng không chép được vào " + project.getRefSaveDir() + ": " + e.getMessage();
                update(refId, x -> x.setImageError(msg));
                throw new IllegalStateException(msg);
            }
        }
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
        if (pending != null) files.deleteFileQuietly(pending);
    }

    /** Xoá ảnh chờ duyệt của mã trước khi tạo lại (không lưu entity – người gọi lưu). */
    public void discardPending(ScriptReference r) {
        if (r.getPendingFileId() != null) {
            files.deleteFileQuietly(r.getPendingFileId());
            r.setPendingFileId(null);
        }
    }





    /** Ảnh gốc đã duyệt và còn dùng được (file trên máy hoặc URL ModelArk còn hạn). */
    boolean baseReady(ScriptReference base) {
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


    static final long NETWORK_PAUSE_SECONDS = 30;

    enum Network { NONE, NOT_SENT, MAYBE_SENT }



    void retryOrFail(Long refId, int max, String msg) {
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

    void fail(Long refId, String msg) {
        update(refId, x -> {
            x.setImageStatus(ImageStatus.FAILED);
            x.setImageError(msg);
        });
    }

    /** Khoá riêng cho ghi ảnh (26/12/2026): không chờ cả lượt dispatch() mỗi lần luồng tạo ảnh ghi tiến độ. Thứ tự khoá luôn this → refLock. */
    private final Object refLock = new Object();

    void update(Long id, Consumer<ScriptReference> change) {
        synchronized (refLock) {
            references.findById(id).ifPresent(r -> {
                change.accept(r);
                if (r.getImageError() != null && r.getImageError().length() > 2000) r.setImageError(r.getImageError().substring(0, 2000));
                references.save(r);
            });
        }
    }


    /** Có ảnh đang chờ / đang tạo / chờ duyệt trong dự án (bộ chạy video không tạm dừng dự án khi còn ảnh này). */
    public boolean hasPendingImages(Long projectId) {
        return references.countByProjectIdAndImageStatusIn(projectId, Set.of(ImageStatus.PENDING, ImageStatus.GENERATING, ImageStatus.REVIEW)) > 0;
    }

    @PreDestroy
    void shutdown() {
        pool.shutdown(); // không ngắt luồng: ngắt lúc đang ghi có thể làm hỏng file H2 (AppStopper đã chờ việc dừng)
    }
}
