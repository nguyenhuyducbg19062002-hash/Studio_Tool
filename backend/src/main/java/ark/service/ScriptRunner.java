package ark.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
import ark.entity.ScriptClip;
import ark.entity.ScriptProject;
import ark.entity.ScriptReference;
import ark.exception.GlobalExceptionHandler;
import ark.integration.byteplus.ArkClient;
import ark.integration.byteplus.ArkException;
import ark.integration.byteplus.Json;
import ark.integration.byteplus.Models;
import ark.integration.byteplus.SavedOutput;
import ark.integration.byteplus.VideoGenerator;
import ark.repository.ScriptClipRepository;
import ark.repository.ScriptProjectRepository;
import ark.repository.ScriptReferenceRepository;
import ark.service.access.SubmitUncertain;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Bộ chạy hàng đợi kịch bản (giống Flow Batch Studio, nhưng chạy ngay trong Spring):
 * cứ 3 giây lấy clip PENDING của các dự án đang RUNNING (ưu tiên clip làm lại, rồi theo thứ tự kịch bản),
 * chỉ lấy clip đã đủ ảnh tham chiếu, giữ tối đa maxParallel clip đang tạo mỗi dự án.
 * <p>
 * Mỗi clip: gửi task Seedance → theo dõi tới khi xong → tải video về output/videos/&lt;dự án&gt;/&lt;mã clip&gt;.mp4.
 * Xử lý lỗi:
 * <ul>
 * <li>429 / quota: đưa clip lại hàng đợi (không tính lần thử), dự án nghỉ 60s;</li>
 * <li>401/403, model chưa mở, chưa có API key: đưa clip lại hàng đợi và tạm dừng dự án (cần người xử lý);</li>
 * <li>5xx, mạng, task lỗi nội bộ: thử lại tới maxAttempts; nếu task đã tạo thì lần sau chỉ theo dõi tiếp, không gửi lại;</li>
 * <li>nội dung bị từ chối, tham số sai: FAILED ngay.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScriptRunner implements ark.service.access.BackgroundWork {
    static final long COOLDOWN_SECONDS = 60;

    private final Config config;
    final ScriptProjectRepository projects;
    final ScriptClipRepository clips;
    final ScriptReferenceRepository references;
    final FileLibraryService fileLibrary;
    private final AssetLibraryService assetLibrary;
    final ScriptBlockAnalyzer blockAnalyzer;
    final BotsdService botsd;
    final MuseService muse;
    final Api888Service api888;
    final ark.service.api888.Api888Pool api888Pool;
    final BoyesirService boyesir;
    final ark.service.oneroute.OneRouteService oneroute;
    final ark.service.vipprompt.VippromptService vipprompt;
    final ark.service.veo.VeoClipRunner veoRunner;
    final ark.service.access.WorkGate gate;
    final ark.service.access.NetworkProbe network;

    static final String VEO_PREFIX = ark.service.veo.VeoClipRunner.TASK_PREFIX;

    /** taskId của clip chạy qua 888API có tiền tố này. */
    static final String API888_PREFIX = "888:";
    /** taskId của clip chạy qua boyesir.com có tiền tố này. */
    static final String BOYESIR_PREFIX = "boyesir:";
    /** taskId của clip chạy qua 1Route có tiền tố này. */
    static final String ONEROUTE_PREFIX = "1r:";

    /** taskId của clip chạy qua BOTSD có tiền tố này (phân biệt với task BytePlus). */
    static final String BOTSD_PREFIX = "botsd:";
    /** taskId của clip chạy qua Muse (muse.ai): "muse:" + đường dẫn đoạn chat. */
    static final String MUSE_PREFIX = "muse:";
    /** Gửi task BOTSD lần lượt: lỗi mạng lúc gửi thì so lịch sử trước/sau để biết task đã được nhận chưa (tránh trừ Point 2 lần). */
    final Object botsdCreateLock = new Object();

    /** Tiền tố lý do chặn khi chính Virtual Portrait từ chối ảnh → cần người thay ảnh. */
    public static final String VP_FAILED = "Virtual Portrait từ chối ảnh";

    /** Clip phải chờ vì ảnh tham chiếu chưa dùng được (VP từ chối…) – đưa clip về hàng đợi, không tính lỗi. */
    static final class RefBlocked extends Exception {
        RefBlocked(String m) {
            super(m);
        }
    }

    private final ExecutorService pool = Executors.newCachedThreadPool(); // số luồng = tổng "song song" của các dự án
    /** clipId → projectId của các clip đang chạy trong tiến trình này. */
    private final Map<Long, Long> active = new ConcurrentHashMap<>();
    final Set<Long> cancelRequested = ConcurrentHashMap.newKeySet();
    /** Log ngắn gần nhất của từng clip đang chạy (hiện trên giao diện). */
    private final Map<Long, String> lastLog = new ConcurrentHashMap<>();

    // các phần tách riêng (25/12/2026)
    final ClipRunnerVeo veoPart = new ClipRunnerVeo(this);
    private final ClipRunnerBotsd botsdPart = new ClipRunnerBotsd(this);
    private final ClipRunnerMuse musePart = new ClipRunnerMuse(this);
    private final ClipRunnerOneRoute oneRoutePart = new ClipRunnerOneRoute(this);
    private final ClipRunnerVipprompt vippromptPart = new ClipRunnerVipprompt(this);
    private final ClipRunnerBoyesir boyesirPart = new ClipRunnerBoyesir(this);
    final ClipRunnerApi888 api888Part = new ClipRunnerApi888(this);
    final ClipErrorPolicy errors = new ClipErrorPolicy(this);
    final ClipSender sender = new ClipSender(this);

    /** Mỗi phút xem lại clip "đang tạo" mà không còn luồng nào chạy. */
    static final long ORPHAN_CHECK_MS = 60_000;
    private long lastOrphanCheck = System.currentTimeMillis();

    /**
     * Clip kẹt GENERATING (25/12/2026): luồng chạy clip bị lỗi ngay lúc ghi kết quả (khoá DB hết giờ…) thì thoát mà clip vẫn
     * "đang tạo" mãi, không ai chạy tiếp (trước đây chỉ khởi động lại app mới gỡ được). Đưa về hàng chờ, GIỮ taskId → lần chạy
     * sau theo dõi tiếp task cũ, không gửi lại (không tính tiền 2 lần).
     */
    void requeueOrphans() {
        sender.failUnsure();
        for (ScriptClip c : clips.findByStatus(ScriptClip.Status.GENERATING)) {
            if (active.containsKey(c.getId())) continue;
            if (clips.moveIf(c.getId(), ScriptClip.Status.GENERATING, ScriptClip.Status.PENDING,
                    "Bộ chạy mất dấu clip – tự xếp lại" + (c.getTaskId() == null ? "" : ", theo dõi tiếp task " + c.getTaskId()), null, null) > 0) {
                log.warn("Clip {} ({}) kẹt đang tạo không có luồng chạy – đưa về hàng chờ (task {})", c.getId(), c.getCode(), c.getTaskId());
            }
        }
    }

    /** Backend khởi động lại: clip đang tạo dở quay về hàng đợi (giữ taskId → chỉ theo dõi tiếp, không gửi lại). */
    @EventListener(ApplicationReadyEvent.class)
    public void recover() {
        sender.failUnsure();
        int c = clips.updateStatus(ScriptClip.Status.GENERATING, ScriptClip.Status.PENDING);
        int p = projects.updateStatus(ScriptProject.Status.RUNNING, ScriptProject.Status.PAUSED,
                "Backend vừa khởi động lại – bấm Chạy để tiếp tục");
        if (c + p > 0) log.info("Script runner recovered {} clip(s), paused {} project(s)", c, p);
    }

    public boolean isActive(Long clipId) {
        return active.containsKey(clipId);
    }

    public String lastLog(Long clipId) {
        return lastLog.get(clipId);
    }

    /** @return true nếu clip đang chạy và đã được yêu cầu dừng */
    public boolean requestCancel(Long clipId) {
        if (!active.containsKey(clipId)) return false;
        cancelRequested.add(clipId);
        return true;
    }

    /** Dấu trong lý do tạm dừng: dự án chờ tài khoản Google có credit lại → VeoAccountKeeper tự cho chạy tiếp. */
    public static final String WAIT_ACCOUNT = "app tự chạy tiếp khi tài khoản Google có credit lại (kiểm tra mỗi phút)";

    /** Dự án đang tạm dừng vì hết tài khoản Veo dùng được. */
    public static boolean waitingForAccount(ScriptProject p) {
        return p.getStatus() == ScriptProject.Status.PAUSED && p.getPausedReason() != null && p.getPausedReason().contains(WAIT_ACCOUNT);
    }

    /** Cho dự án chờ tài khoản chạy tiếp (giữ nguyên lượt "chỉ clip đã chọn" nếu có). */
    public void resumeWaitingProject(Long projectId) {
        updateProject(projectId, p -> {
            if (waitingForAccount(p)) {
                p.setStatus(ScriptProject.Status.RUNNING);
                p.setPausedReason(null);
                p.setCooldownUntil(null);
            }
        });
    }

    @Scheduled(fixedDelay = 1500, initialDelay = 5000)
    public synchronized void dispatch() {
        if (!gate.running()) return;
        if (System.currentTimeMillis() - lastOrphanCheck > ORPHAN_CHECK_MS) {
            lastOrphanCheck = System.currentTimeMillis();
            try {
                requeueOrphans();
            } catch (Exception e) {
                log.warn("Kiểm tra clip mất dấu lỗi: {}", e.toString());
            }
        }
        for (ScriptProject p : projects.findByStatus(ScriptProject.Status.RUNNING)) {
            try {
                dispatch(p);
            } catch (Exception e) {
                log.error("Dispatch failed for script project {}", p.getId(), e);
            }
        }
    }

    /** Nghỉ trước khi thử lại nơi không nối được dù máy có mạng: 1, 2, 3… phút, để 3 lần thử không hết trong vài giây. */
    @org.springframework.beans.factory.annotation.Value("${app.host-retry-ms:60000}")
    private long hostRetryMs;
    private final Map<Long, Instant> restUntil = new ConcurrentHashMap<>();

    Instant restUntil(Long clipId) {
        int tried = clips.findById(clipId).map(ScriptClip::getAttempt).orElse(0);
        return Instant.now().plusMillis(hostRetryMs * (tried + 1));
    }

    void rest(Long clipId) {
        restUntil.put(clipId, restUntil(clipId));
    }

    private void dispatch(ScriptProject p) {
        if (p.getCooldownUntil() != null && p.getCooldownUntil().isAfter(Instant.now())) return;
        long running = active.values().stream().filter(p.getId()::equals).count();
        // Đủ luồng rồi thì thôi, khỏi tải lại toàn bộ ảnh / clip chờ của dự án mỗi 1,5 giây (kết quả y như vòng lặp dưới)
        if (running > 0 && running >= p.getMaxParallel()) return;
        Map<String, ScriptReference> refs = references.findByProjectIdOrderByKindAscCodeAsc(p.getId()).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        List<ScriptClip> queue = clips.findByProjectIdAndStatusOrderByRunPriorityDescSeqAsc(p.getId(), ScriptClip.Status.PENDING);
        int blocked = 0;
        Set<String> missingCodes = new java.util.TreeSet<>();
        RefCheck check = new RefCheck(refs, p.sendsRawImages());
        boolean resting = false;
        for (ScriptClip c : queue) {
            if (running >= p.getMaxParallel()) return;
            // chốt cuối: đã bỏ khỏi Excel (không ai chọn đích danh) hoặc giống hệt clip đã trả tiền mà chưa hỏi thì không gửi
            if (c.droppedFromExcel() && c.getRunPriority() == 0 || c.isTwin()) {
                clips.cancelPending(c.getId(), c.isTwin() ? "Giống hệt clip đã trả tiền " + c.getTwinOf() + " – bấm “Tạo lại” nếu vẫn muốn gửi"
                        : "Đã bỏ khỏi Excel – không chạy nữa (nhập lại file có clip này để chạy)", Instant.now());
                continue;
            }
            Instant rest = restUntil.get(c.getId());
            if (rest != null && rest.isAfter(Instant.now()) && c.getTaskId() != null) {
                resting = true;
                continue;
            }
            if (active.containsKey(c.getId()) || c.maybeSent()) continue;
            if (p.isOnlySelected() && !c.isRunSelected()) continue; // chỉ chạy clip / cảnh đã chọn
            List<String> missing = c.getTaskId() != null ? List.of() : check.missing(c); // đã gửi thì chỉ lấy về, không cần ảnh
            if (!missing.isEmpty()) {
                blocked++;
                missingCodes.addAll(missing);
                continue;
            }
            active.put(c.getId(), p.getId());
            if (clips.claim(c.getId(), Instant.now()) == 0) { // vừa bị huỷ / sửa
                active.remove(c.getId());
                continue;
            }
            lastLog.put(c.getId(), "Đang chuẩn bị…");
            running++;
            Long id = c.getId();
            pool.submit(() -> run(id));
        }
        if (running > 0 || resting) return;
        // Không còn gì để chạy
        ScriptProject fresh = projects.findById(p.getId()).orElse(null);
        if (fresh == null || fresh.getStatus() != ScriptProject.Status.RUNNING) return;
        // Chỉ chờ khi chính các mã đang thiếu có ảnh đang tạo / chờ duyệt (25/12/2026: trước đây một ảnh KHÔNG liên quan đang chờ duyệt
        // cũng làm dự án "Đang chạy" mãi, không làm gì, không có lý do tạm dừng)
        Set<ScriptReference.ImageStatus> busyImage = Set.of(ScriptReference.ImageStatus.PENDING, ScriptReference.ImageStatus.GENERATING,
                ScriptReference.ImageStatus.REVIEW);
        if (blocked > 0 && refs.values().stream().anyMatch(r -> missingCodes.contains(r.getCode()) && busyImage.contains(r.getImageStatus()))) {
            return; // ảnh tham chiếu đang được tạo / chờ duyệt – clip sẽ chạy khi ảnh được duyệt
        }
        if (blocked > 0) {
            fresh.setStatus(ScriptProject.Status.PAUSED);
            List<String> blockedCodes = refs.values().stream().filter(check::blocked).map(ScriptReference::getCode)
                    .filter(missingCodes::contains).sorted().toList();
            if (!blockedCodes.isEmpty()) {
                String tos = assetLibrary.tosUnavailable();
                fresh.setPausedReason(blocked + " clip chờ ảnh bị chặn: " + String.join(", ", blockedCodes)
                        + (assetLibrary.vpReady() && tos != null ? ". " + tos + " – hoặc thay bằng ảnh tạo AI (“Tạo lại AI”), rồi bấm Chạy."
                        : assetLibrary.vpReady() ? ". Virtual Portrait đã từ chối các ảnh này – thay ảnh khác hoặc bấm “Tạo lại AI”, rồi bấm Chạy."
                        : ". Nhập AK/SK (Cài đặt) và chọn asset group (trang Virtual Portrait) để app tự đẩy ảnh lên Virtual Portrait, rồi bấm Chạy."));
                projects.save(fresh);
                return;
            }
            List<String> foreign = missingCodes.stream().filter(check::foreign).toList();
            if (!foreign.isEmpty()) {
                fresh.setPausedReason(blocked + " clip chờ ảnh: mã " + String.join(", ", foreign)
                        + " đang trỏ tới ảnh của dự án khác – vào tab Ảnh tham chiếu chọn lại ảnh cho dự án này, rồi bấm Chạy.");
                projects.save(fresh);
                return;
            }
            String list = String.join(", ", missingCodes);
            if (list.length() > 380) list = list.substring(0, 380) + "… (" + missingCodes.size() + " mã)";
            fresh.setPausedReason(blocked + " clip đang chờ ảnh tham chiếu – thiếu: " + list);
        } else if (fresh.isOnlySelected()) {
            finishSelected(fresh);
            return;
        } else {
            long ok = clips.countByProjectIdAndStatus(p.getId(), ScriptClip.Status.SUCCEEDED);
            long maybe = clips.findByProjectIdAndStatusOrderByRunPriorityDescSeqAsc(p.getId(), ScriptClip.Status.FAILED).stream().filter(ScriptClip::maybeSent).count();
            long failed = clips.countByProjectIdAndStatus(p.getId(), ScriptClip.Status.FAILED) - maybe;
            fresh.setStatus(ScriptProject.Status.DONE);
            fresh.setPausedReason("Đã chạy xong: " + ok + " thành công" + (failed > 0 ? ", " + failed + " lỗi" : "")
                    + (maybe > 0 ? ", " + maybe + " chưa chắc đã gửi" : ""));
        }
        projects.save(fresh);
    }

    /**
     * Lượt "chỉ chạy clip đã chọn" đã xong: bỏ đánh dấu, dự án về DONE nếu không còn clip chờ, nếu không thì PAUSED
     * (các clip khác vẫn chờ – bấm Chạy video để chạy hết).
     */
    private void finishSelected(ScriptProject fresh) {
        List<ScriptClip> picked = clips.findByProjectIdOrderBySeq(fresh.getId()).stream().filter(ScriptClip::isRunSelected).toList();
        long ok = picked.stream().filter(c -> c.getStatus() == ScriptClip.Status.SUCCEEDED).count();
        long failed = picked.stream().filter(c -> c.getStatus() == ScriptClip.Status.FAILED).count();
        long left = clips.countByProjectIdAndStatus(fresh.getId(), ScriptClip.Status.PENDING);
        clips.clearRunSelected(fresh.getId());
        fresh.setOnlySelected(false);
        String done = "Đã chạy xong " + picked.size() + " clip đã chọn: " + ok + " thành công" + (failed > 0 ? ", " + failed + " lỗi" : "");
        if (left > 0) {
            fresh.setStatus(ScriptProject.Status.PAUSED);
            fresh.setPausedReason(done + ". Còn " + left + " clip chưa chạy – bấm “Chạy video” để chạy hết.");
        } else {
            fresh.setStatus(ScriptProject.Status.DONE);
            fresh.setPausedReason(done);
        }
        projects.save(fresh);
    }

    /** Mã tham chiếu của clip chưa gán ảnh hoặc ảnh đã bị xoá khỏi máy. */
    public List<String> missingRefs(ScriptClip c, Map<String, ScriptReference> refs) {
        return refCheck(refs).missing(c);
    }

    /** RefCheck theo nguồn video của dự án chứa các mã (BOTSD / 888API gửi ảnh thẳng → không tính chặn Virtual Portrait). */
    public RefCheck refCheck(Map<String, ScriptReference> refs) {
        boolean raw = refs.values().stream().findFirst().map(ScriptReference::getProjectId).flatMap(projects::findById)
                .map(ScriptProject::sendsRawImages).orElse(false);
        return new RefCheck(refs, raw);
    }

    /**
     * Kiểm tra mã ảnh cho nhiều clip một lượt: mỗi mã chỉ tra DB / ổ đĩa một lần (thay vì một lần cho mỗi clip dùng mã đó).
     * Dùng trong một lần điều phối / một request, không giữ lâu.
     */
    public final class RefCheck {
        private final Map<String, ScriptReference> refs;
        private final Map<String, Boolean> noFile = new java.util.HashMap<>();
        private final Map<String, Boolean> unusable = new java.util.HashMap<>();
        /** File của mọi mã, tải một lần bằng một truy vấn (thay vì một truy vấn cho mỗi mã). */
        private final Map<Long, GeneratedFile> files;
        /** Nguồn gửi ảnh thẳng (BOTSD / 888API): chỉ cần có file, bỏ qua chặn Virtual Portrait. */
        private final boolean raw;
        private ScriptProject project;
        private boolean projectLoaded;

        private ScriptProject project() {
            if (!projectLoaded) {
                projectLoaded = true;
                project = refs.values().stream().findFirst().map(ScriptReference::getProjectId).flatMap(projects::findById).orElse(null);
            }
            return project;
        }

        /** Mã trỏ tới file của dự án khác (dữ liệu lạ – luồng bình thường đã chép ảnh thành file riêng của dự án). */
        public boolean foreign(String code) {
            ScriptReference r = refs.get(code);
            if (r == null || r.getFileId() == null) return false;
            GeneratedFile f = files.get(r.getFileId());
            return f != null && f.getProjectId() != null && !f.getProjectId().equals(r.getProjectId());
        }

        RefCheck(Map<String, ScriptReference> refs, boolean raw) {
            this.refs = refs;
            this.raw = raw;
            List<Long> ids = refs.values().stream().map(ScriptReference::getFileId).filter(java.util.Objects::nonNull).distinct().toList();
            this.files = ids.isEmpty() ? Map.of() : fileLibrary.existing(ids).stream()
                    .collect(Collectors.toMap(GeneratedFile::getId, f -> f, (a, b) -> a));
        }

        public List<String> missing(ScriptClip c) {
            if (raw) return missingFiles(c);
            List<String> out = new ArrayList<>();
            for (String code : c.refList()) if (unusable(code)) out.add(code);
            return out;
        }

        /** Mã chưa có ảnh dùng được (bỏ qua chặn Virtual Portrait – dùng cho BOTSD, ảnh gửi thẳng base64). */
        public List<String> missingFiles(ScriptClip c) {
            List<String> out = new ArrayList<>();
            for (String code : c.refList()) if (noFile(code)) out.add(code);
            return out;
        }

        /** Chưa gán ảnh hoặc ảnh không còn dùng được. */
        public boolean noFile(String code) {
            return noFile.computeIfAbsent(code, k -> {
                ScriptReference r = refs.get(k);
                // Đang tạo / chờ duyệt ảnh mới → chưa dùng ảnh cũ
                return r == null || r.getFileId() == null || r.isAwaitingImage() || !fileUsable(files.get(r.getFileId())) || foreign(k);
            });
        }

        /** Thiếu ảnh hoặc ảnh đang bị chặn. */
        public boolean unusable(String code) {
            return unusable.computeIfAbsent(code, k -> noFile(k) || isBlocked(refs.get(k), files.get(refs.get(k).getFileId()), project()));
        }

        /** Như {@link ScriptRunner#isBlocked(ScriptReference)} nhưng dùng file đã tải sẵn. */
        public boolean blocked(ScriptReference r) {
            if (raw) return false;
            return isBlocked(r, r.getFileId() == null ? null : files.get(r.getFileId()), project());
        }
    }

    /** Ảnh bị chặn và chưa được đẩy Virtual Portrait (asset Active thì gửi asset:// → không còn bị chặn). */
    public boolean isBlocked(ScriptReference r) {
        if (r.getBlockedReason() == null) return false;
        return isBlocked(r, r.getFileId() == null ? null : fileLibrary.existing(List.of(r.getFileId())).stream().findFirst().orElse(null),
                projects.findById(r.getProjectId()).orElse(null));
    }

    private boolean isBlocked(ScriptReference r, GeneratedFile f, ScriptProject project) {
        if (r.getBlockedReason() == null) return false;
        try {
            if (f == null) return true;
            if (f.getAssetId() != null && "Active".equals(f.getAssetStatus())) return false;
            if (assetLibrary.cachedAssetFor(r.getCode(), project) != null) return false; // có asset VP trùng tên → gắn khi gửi clip
            if (r.getBlockedReason().startsWith(VP_FAILED)) return true;
            return !assetLibrary.canPush(f); // đẩy được VP (AK/SK + group + TOS / URL gốc) → app tự đẩy khi gửi clip
        } catch (Exception e) {
            return true;
        }
    }

    /** Ảnh gốc do Seedream 5.0 tạo, URL còn hạn → BytePlus tin cậy, không cần Virtual Portrait. */
    private static boolean trustedOutput(GeneratedFile f) {
        String m = f.getModel() == null ? "" : f.getModel();
        return f.isSourceUrlValid() && (m.startsWith("seedream-5") || m.startsWith("dola-seedream-5"));
    }

    /** Ảnh nhân vật lấy từ máy (hoặc ảnh từng bị chặn) cần đưa lên Virtual Portrait trước khi gửi Seedance. */
    private boolean needsVirtualPortrait(ScriptReference r, GeneratedFile f) {
        if (f.getAssetId() != null && "Active".equals(f.getAssetStatus())) return false;
        if (r.getBlockedReason() != null) return true;
        return r.getKind() == ScriptReference.Kind.CHARACTER && !trustedOutput(f);
    }

    /** Ảnh dùng được: asset Active hoặc file còn trên máy. */
    public boolean fileUsable(Long fileId) {
        try {
            return fileUsable(fileLibrary.get(fileId));
        } catch (Exception e) {
            return false;
        }
    }

    private boolean fileUsable(GeneratedFile f) {
        if (f == null) return false;
        if (f.getAssetId() != null && "Active".equals(f.getAssetStatus())) return true;
        try {
            return Files.isRegularFile(fileLibrary.pathOf(f));
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- chạy một clip ----------

    /** 888API trục trặc: nghỉ rồi gửi lại, không trừ lần thử. */
    final Api888Outage api888Outage = new Api888Outage();

    static final class TaskFailed extends Exception {
        final String code;

        TaskFailed(String code, String message) {
            super(message);
            this.code = code == null ? "" : code;
        }
    }

    private void run(Long clipId) {
        Consumer<String> say = msg -> lastLog.put(clipId, msg);
        ScriptClip clip = null;
        ScriptProject project = null;
        try {
            clip = clips.findById(clipId).orElseThrow();
            project = projects.findById(clip.getProjectId()).orElseThrow();
            // Task đã gửi thì theo dõi ở đúng nơi đã gửi; clip mới gửi theo nguồn của dự án
            if (clip.getTaskId() != null ? clip.getTaskId().startsWith(VEO_PREFIX) : usesVeo(clip, project)) {
                veoPart.runVeo(clip, project, say);
                return;
            }
            if (clip.getTaskId() != null ? clip.getTaskId().startsWith(BOTSD_PREFIX) : project.isBotsd()) {
                botsdPart.runBotsd(clip, project, say);
                return;
            }
            if (clip.getTaskId() != null ? clip.getTaskId().startsWith(MUSE_PREFIX) : project.isMuse()) {
                musePart.runMuse(clip, project, say);
                return;
            }
            if (clip.getTaskId() != null ? clip.getTaskId().startsWith(ONEROUTE_PREFIX) : project.isOneRoute()) {
                oneRoutePart.runOneRoute(clip, project, say);
                return;
            }
            if (clip.getTaskId() != null ? clip.getTaskId().startsWith(ark.service.vipprompt.VippromptService.TASK_PREFIX) : project.isVipprompt()) {
                vippromptPart.runVipprompt(clip, project, say);
                return;
            }
            if (clip.getTaskId() != null ? clip.getTaskId().startsWith(BOYESIR_PREFIX) : project.isBoyesir()) {
                boyesirPart.runBoyesir(clip, project, say);
                return;
            }
            if (clip.getTaskId() != null ? clip.getTaskId().startsWith(API888_PREFIX) : project.isApi888()) {
                api888Part.runApi888(clip, project, say);
                return;
            }
            ArkClient client = ArkClient.from(config);

            String taskId = clip.getTaskId();
            if (taskId == null) {
                Models.VideoModel model = Models.video(project.getModel());
                VideoGenerator.Params p = params(clip, project, model, say);
                say.accept("Đang gửi task lên Seedance (BytePlus " + model.id() + ")…");
                taskId = send(clipId, "BytePlus · " + model.id(), () -> submitBytePlus(client, p, say));
            } else {
                say.accept("Theo dõi tiếp task " + taskId);
            }

            Map<String, Object> task = VideoGenerator.waitFor(client, taskId, say, () -> halted(clipId));
            if (task == null) {
                throwIfStopped(clipId);
                task = stopped(client, clipId, taskId);
                if (task == null) return;
            }
            String status = Json.str(task, "status");
            if (!"succeeded".equals(status)) {
                throw new TaskFailed(Json.str(task, "error", "code"),
                        "Task " + status + (Json.str(task, "error", "message") != null
                                ? ": " + Json.str(task, "error", "code") + " – " + Json.str(task, "error", "message") : ""));
            }
            String url = Json.str(task, "content", "video_url");
            if (url == null) throw new IOException("Task thành công nhưng không có video_url");
            String fmt = Json.str(task, "output_format");
            Path target = freeTarget(project, clip, fmt == null ? "mp4" : fmt);
            say.accept("Đang tải video…");
            client.download(url, target);
            GeneratedFile f = fileLibrary.recordFor(project.getId(), new SavedOutput(target, url), Json.str(task, "model") != null ? Json.str(task, "model") : project.getModel(), clip.getPrompt(), taskId);
            assetHeals.remove(clipId);
            updateClip(clipId, c -> {
                c.setStatus(ScriptClip.Status.SUCCEEDED);
                c.setFileId(f.getId());
                c.setError(null);
                c.setFinishedAt(Instant.now());
            });
        } catch (Exception e) {
            errors.handleError(clipId, project, e);
        } finally {
            active.remove(clipId);
            cancelRequested.remove(clipId);
            lastLog.remove(clipId);
        }
    }

    /**
     * Người dùng bấm Dừng. Lệnh xóa của BytePlus hủy task đang chờ nhưng cũng xóa luôn task ĐÃ XONG (mất video đã trả tiền) nên phải
     * hỏi trạng thái trước: đã xong thì trả task để lấy về, đang chờ mới hủy, còn lại chỉ ngừng theo dõi và giữ mã.
     */
    private Map<String, Object> stopped(ArkClient client, Long clipId, String taskId) {
        boolean cancelled = false;
        try {
            Map<String, Object> task = client.getVideoTask(taskId);
            String status = Json.str(task, "status");
            if ("succeeded".equals(status)) return task;
            cancelled = "failed".equals(status) || "cancelled".equals(status) || "expired".equals(status);
            if ("queued".equals(status) && clips.findById(clipId).map(c -> c.getAttachedFrom() == null).orElse(false)) {
                client.deleteVideoTask(taskId);
                cancelled = true;
            }
        } catch (Exception e) {
            log.info("Clip {}: không hủy được task {}: {}", clipId, taskId, GlobalExceptionHandler.describe(e));
        }
        finish(clipId, ScriptClip.Status.CANCELLED, cancelled ? "Đã dừng theo yêu cầu"
                : "Đã dừng theo dõi – BytePlus không hủy được, video vẫn được tạo và tính tiền. Bấm “Lấy tiếp” để nhận video.", cancelled);
        return null;
    }

    /**
     * Gửi clip lên BytePlus. Hết giờ / đứt kết nối SAU khi đã gửi (25/12/2026), lỗi máy chủ 5xx, hay trả lời không có mã task
     * (02/01/2027) → có thể đã nhận và tính tiền: không tự gửi lại. Chưa nối được tới máy chủ thì vẫn thử lại như cũ.
     */
    private static String submitBytePlus(ArkClient client, VideoGenerator.Params p, Consumer<String> say) throws Exception {
        Map<String, Object> body = VideoGenerator.buildBody(p, say);
        try {
            return VideoGenerator.submit(client, p, body, say);
        } catch (IOException e) {
            if (!SubmitUncertain.unclear(e)) throw e;
            throw SubmitUncertain.of("BytePlus", "tab Task video", e);
        }
    }

    // ---------- Veo (engine Vidora) – logic ở package ark.service.veo ----------

    /** Clip này chạy Veo: dự án chọn Veo và clip chưa bị chuyển sang Seedance. */
    static boolean usesVeo(ScriptClip c, ScriptProject p) {
        return p.isVeo() && !"SEEDANCE".equals(c.getEngine());
    }

    /** Nền tảng riêng của clip cho giao diện: SEEDANCE (đã chuyển), VEO (đang có job Veo), null = theo dự án. */
    public String engineOf(ScriptClip c) {
        if (c.getEngine() != null) return c.getEngine();
        if (c.getTaskId() != null && c.getTaskId().startsWith(VEO_PREFIX)) return "VEO";
        return null;
    }




    // ---------- BOTSD ----------

    static final long BOTSD_POLL_MS = 15_000;
    static final long MAX_IMAGE_BYTES = 30L * 1024 * 1024;


    // ---------- Muse (muse.ai, điều khiển Chrome) ----------


    /** Ảnh tham chiếu của clip theo đúng thứ tự mã, là file trên máy (jpg / png / webp ≤30MB). */
    List<Path> refImages(ScriptClip clip, ScriptProject project, int max, String source) throws IOException {
        List<String> codes = clip.refList();
        if (codes.size() > max) throw new IllegalArgumentException(source + " nhận tối đa " + max + " ảnh, clip có " + codes.size() + " ảnh");
        Map<String, ScriptReference> refs = references.findByProjectIdOrderByKindAscCodeAsc(project.getId()).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        List<Path> out = new ArrayList<>();
        for (String code : codes) {
            ScriptReference r = refs.get(code);
            if (r == null || r.getFileId() == null) throw new IllegalArgumentException("Chưa gán ảnh cho mã " + code);
            Path path = fileLibrary.pathOf(fileLibrary.get(r.getFileId()));
            if (!Files.isRegularFile(path)) throw new IllegalArgumentException("Ảnh của mã " + code + " không còn trên máy – " + source + " cần file ảnh");
            if (Files.size(path) > MAX_IMAGE_BYTES) throw new IllegalArgumentException("Ảnh " + path.getFileName() + " của mã " + code + " > 30 MB");
            out.add(path);
        }
        return out;
    }


    /** Định dạng ảnh theo nội dung (chữ ký đầu file), không có thì theo đuôi file. */
    static String imageMime(byte[] b, String name) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "image/png";
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B'
                && b[11] == 'P') return "image/webp";
        return imageMime(name);
    }

    static String imageMime(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".webp")) return "image/webp";
        return null;
    }



    // ---------- 1Route (video.1route.dev) ----------


    // ---------- boyesir.com ----------





    // ---------- 888API ----------

    static final long API888_POLL_MS = 8_000;
    /** Số lần liền 888API trả fail_to_fetch_task khi xem tiến độ (mỗi lần chờ 30s ≈ 10 phút) trước khi tính 1 lần thử. */
    static final int API888_FETCH_RETRIES = 20;


    /** 888API không đọc được link ảnh tham chiếu dù đã đổi link mới vài lần (task chưa tạo, không tốn tiền). */
    static final class Api888RefUnreadable extends IllegalStateException {
        Api888RefUnreadable(String m) {
            super(m);
        }
    }

    /** Số lần đổi link mới cho ảnh 888API không đọc được trước khi báo lỗi clip. */
    static final int API888_REF_RELINKS = 3; // mỗi lần đổi link là một chỗ để ảnh khác (Api888Service.rotation)



    /** Vòng chờ phải thoát: người dùng bấm Dừng, hoặc app dừng việc nền. */
    boolean halted(Long clipId) {
        return cancelRequested.contains(clipId) || !gate.running();
    }

    /** Vòng chờ vừa thoát mà không phải người dùng bấm Dừng → clip về hàng chờ, giữ mã việc, không coi là đã hủy. */
    void throwIfStopped(Long clipId) throws ark.service.access.WorkGate.Stopped {
        if (!cancelRequested.contains(clipId)) throw new ark.service.access.WorkGate.Stopped();
    }

    /** {@link ClipSender#send} */
    String send(Long clipId, String via, java.util.concurrent.Callable<String> submit) throws Exception {
        return sender.send(clipId, via, submit);
    }

    @Override
    public int activeWork() {
        return active.size();
    }

    @Override
    public synchronized void parked(String reason) {
        projects.updateStatus(ScriptProject.Status.RUNNING, ScriptProject.Status.PAUSED, reason);
    }

    /** 888API từ chối tạo task (fail_to_fetch_task khi gửi): chưa có task, gửi lại ngay vô ích → báo lỗi, gợi ý đổi model. */
    static final class Api888SubmitRejected extends IllegalStateException {
        Api888SubmitRejected(String m) {
            super(m);
        }
    }





    /** Giới hạn độ dài prompt 888API học được từ lỗi máy chủ (model → số ký tự), để clip sau báo ngay, không tốn lượt. */
    static final Map<String, Integer> API888_PROMPT_LIMITS = new java.util.concurrent.ConcurrentHashMap<>();
    static final java.util.regex.Pattern PROMPT_LIMIT = java.util.regex.Pattern.compile("(?i)prompt[^0-9]{0,40}(?:cannot|can't|must not|should not|not) exceed (\\d+)");









    /**
     * Có asset Virtual Portrait Active tên trùng mã (tên asset hoặc tên group, vd upload trên console) → tải về thư viện,
     * gán cho mã, bỏ đánh dấu chặn. Trả về file đã gắn asset, hoặc null nếu không có / lỗi.
     */
    private final Object vpLinkLock = new Object();

    private GeneratedFile linkVpAsset(ScriptProject project, ScriptReference r, Consumer<String> say) {
        if (!assetLibrary.hasKeys()) return null;
        try {
            Map<String, Object> hit = assetLibrary.findAssetFor(assetLibrary.activeAssetsCached(false), r.getCode(), project);
            if (hit == null) return null;
            GeneratedFile f;
            // Khoá riêng (25/12/2026): trước đây khoá chung của bộ chạy → một lần tải asset chậm (tới 15 phút) treo việc chia clip
            // và ghi tiến độ của mọi dự án. Vẫn chỉ một lượt gắn asset mỗi lúc để 2 clip không tải trùng một ảnh.
            synchronized (vpLinkLock) {
                f = assetLibrary.fileForAsset(hit, fileLibrary.root().resolve("assets").resolve(project.getFolder()), r.getCode(), project.getId());
                ScriptReference fresh = references.findById(r.getId()).orElse(r);
                fresh.setFileId(f.getId());
                fresh.setBlockedReason(null);
                references.save(fresh);
                r.setFileId(f.getId());
                r.setBlockedReason(null);
            }
            say.accept(r.getCode() + ": dùng asset Virtual Portrait asset://" + f.getAssetId());
            log.info("Mã {} gắn asset VP {}", r.getCode(), f.getAssetId());
            return f;
        } catch (Exception e) {
            log.warn("Không tìm / gắn được asset VP cho {}: {}", r.getCode(), GlobalExceptionHandler.describe(e));
            return null;
        }
    }

    private VideoGenerator.Params params(ScriptClip clip, ScriptProject project, Models.VideoModel model, Consumer<String> say)
            throws Exception {
        Map<String, ScriptReference> refs = references.findByProjectIdOrderByKindAscCodeAsc(project.getId()).stream()
                .collect(Collectors.toMap(ScriptReference::getCode, r -> r, (a, b) -> a));
        List<String> images = new ArrayList<>();
        for (String code : clip.refList()) {
            ScriptReference r = refs.get(code);
            if (r == null || r.getFileId() == null) throw new IllegalArgumentException("Chưa gán ảnh cho mã " + code);
            GeneratedFile f = fileLibrary.get(r.getFileId());
            if (needsVirtualPortrait(r, f)) {
                GeneratedFile linked = linkVpAsset(project, r, say);
                if (linked != null) f = linked;
            }
            if (needsVirtualPortrait(r, f) && assetLibrary.vpReady()) {
                Long clipId = clip.getId();
                boolean ok;
                String tos = assetLibrary.canPush(f) ? null : assetLibrary.tosUnavailable();
                if (tos == null) {
                    say.accept("Đưa ảnh " + code + " lên Virtual Portrait (để BytePlus không chặn mặt người)…");
                    try {
                        ok = assetLibrary.ensureActiveAsset(f, project, m -> say.accept(code + ": " + m), () -> halted(clipId));
                    } catch (IllegalStateException e) {
                        tos = assetLibrary.tosUnavailable();
                        if (tos == null) throw e;
                        ok = false;
                    }
                } else {
                    ok = false;
                }
                if (tos != null) {
                    // Không đẩy được VP vì TOS: ảnh chưa từng bị chặn → gửi thẳng (BytePlus chặn thì blockRefs đánh dấu sau)
                    if (r.getBlockedReason() != null) {
                        throw new RefBlocked("Chờ ảnh: " + code + " – " + r.getBlockedReason() + ". " + tos);
                    }
                    say.accept(code + ": không đẩy được Virtual Portrait (TOS chưa bật) – gửi ảnh trực tiếp");
                    images.add(imageRef(f, code));
                    continue;
                }
                f = fileLibrary.get(r.getFileId());
                if (!ok) {
                    if (halted(clipId)) throw new InterruptedException("cancel");
                    String why = VP_FAILED + ": " + (f.getAssetError() == null ? "asset Failed" : f.getAssetError());
                    r.setBlockedReason(why.length() > 1000 ? why.substring(0, 1000) : why);
                    // Chỉ ghi cột blockedReason: entity r đọc từ đầu lượt gửi, người dùng có thể vừa gán ảnh khác
                    references.setBlockedReason(r.getId(), r.getBlockedReason());
                    throw new RefBlocked("Chờ ảnh: " + code + " – " + why + ". Thay ảnh khác hoặc bấm “Tạo lại AI”.");
                }
                if (r.getBlockedReason() != null) {
                    r.setBlockedReason(null);
                    references.setBlockedReason(r.getId(), null);
                }
            }
            images.add(imageRef(f, code));
        }
        VideoGenerator.Params p = new VideoGenerator.Params();
        p.model = model;
        p.mode = Models.VideoMode.OMNI;
        p.prompt = clip.getPrompt();
        p.refImages = images;
        p.resolution = project.getResolution();
        p.ratio = project.getRatio();
        p.duration = Math.max(model.minDuration(), Math.min(model.maxDuration(), clip.getDuration()));
        p.generateAudio = project.isGenerateAudio();
        p.watermark = false;
        return p;
    }

    /** Ảnh tham chiếu: ưu tiên asset:// (Virtual Portrait – tránh bị chặn mặt người thật), rồi URL gốc còn hạn, rồi file trên máy (base64). */
    private String imageRef(GeneratedFile f, String code) {
        if (f.getAssetId() != null && "Active".equals(f.getAssetStatus())) return "asset://" + f.getAssetId();
        if (f.isSourceUrlValid()) return f.getSourceUrl();
        Path p = fileLibrary.pathOf(f);
        if (!Files.isRegularFile(p)) throw new IllegalArgumentException("Ảnh của mã " + code + " (" + f.getName() + ") không còn trên máy");
        return p.toString();
    }

    /** output/videos/&lt;folder&gt;/&lt;mã&gt;.mp4; nếu đã có (làm lại) thì &lt;mã&gt;_v2.mp4, _v3… để không mất bản cũ. */
    Path freeTarget(ScriptProject project, ScriptClip clip, String ext) throws IOException {
        // Dự án theo thư mục: lưu thẳng vào <dự án>/Videos (tạo nếu chưa có)
        Path dir = project.isFolderProject() ? ProjectFolderService.videoDirOf(project)
                : fileLibrary.root().resolve("videos").resolve(project.getFolder());
        Files.createDirectories(dir);
        String base = ProjectFolderService.videoBaseName(clip);
        Path t = dir.resolve(base + "." + ext);
        for (int v = 2; Files.exists(t); v++) t = dir.resolve(base + "_v" + v + "." + ext);
        return t;
    }

    // ---------- phân loại lỗi ----------


    static final java.util.regex.Pattern MISSING_ASSET =
            java.util.regex.Pattern.compile("asset (asset-[0-9A-Za-z-]+) is not found", java.util.regex.Pattern.CASE_INSENSITIVE);
    /** Mỗi clip tự sửa asset mất tối đa vài lần (tránh lặp mãi nếu asset mới cũng bị từ chối). */
    static final int MAX_ASSET_HEALS = 3;
    final Map<Long, Integer> assetHeals = new ConcurrentHashMap<>();


    /**
     * Quên asset đã bị xoá: file ảnh giữ nguyên trên máy nhưng không còn asset → lần gửi sau app ghép asset khác cùng tên
     * (nếu có) hoặc đẩy lại ảnh lên Virtual Portrait để có asset mới, rồi mới gửi asset://.
     */
    synchronized void forgetAssets(List<String> assetIds) {
        assetLibrary.dropFromCache(assetIds);
        for (String id : assetIds) {
            for (GeneratedFile f : fileLibrary.byAssetId(id)) {
                f.setAssetId(null);
                f.setAssetStatus(null);
                f.setAssetError("Asset " + id + " đã bị xoá trên BytePlus");
                fileLibrary.save(f);
                log.info("Asset {} no longer exists on BytePlus – cleared from file {}", id, f.getName());
            }
        }
    }

    static final java.util.regex.Pattern CONTENT_IDX = java.util.regex.Pattern.compile("content\\[(\\d+)]");








    /** Đưa clip lại hàng đợi, không tính lần thử; giữ taskId để lần sau theo dõi tiếp task cũ thay vì gửi lại. */
    void requeue(Long clipId, String msg) {
        updateClip(clipId, c -> {
            c.setStatus(ScriptClip.Status.PENDING);
            c.setError(msg);
        });
    }

    /** Thêm vào lỗi của clip đã gửi mà việc bên kia chưa hỏng. */
    static final String KEPT = " – Clip đã gửi rồi: bấm “Lấy tiếp” (hoặc “Chạy lại clip lỗi”) để nhận video, không tốn thêm.";

    void finish(Long clipId, ScriptClip.Status status, String error, boolean clearTask) {
        assetHeals.remove(clipId); // chạy lại bằng tay → được tự sửa asset mất từ đầu
        updateClip(clipId, c -> {
            c.setStatus(status);
            c.setError(error);
            c.setFinishedAt(Instant.now());
            if (clearTask) c.setTaskId(null);
            else if (c.getTaskId() != null && status == ScriptClip.Status.FAILED) c.setError(error + KEPT);
        });
    }

    void pause(ScriptProject project, String reason) {
        if (project == null) return;
        updateProject(project.getId(), p -> {
            if (p.getStatus() == ScriptProject.Status.RUNNING) {
                p.setStatus(ScriptProject.Status.PAUSED);
                p.setPausedReason(reason.length() > 500 ? reason.substring(0, 500) : reason);
            }
        });
    }

    /**
     * Khoá riêng cho ghi clip (26/12/2026): trước đây dùng chung khoá với dispatch() → mỗi lần luồng chạy clip ghi tiến độ phải
     * chờ cả lượt điều phối quét xong. dispatch() không lưu thực thể clip (chỉ dùng câu lệnh có điều kiện claim / moveIf), nên
     * tách khoá vẫn an toàn; @DynamicUpdate chỉ ghi cột đã đổi.
     */
    private final Object clipLock = new Object();

    void updateClip(Long id, Consumer<ScriptClip> change) {
        synchronized (clipLock) {
            clips.findById(id).ifPresent(c -> {
                change.accept(c);
                if (c.getError() != null && c.getError().length() > 2000) c.setError(c.getError().substring(0, 2000));
                clips.save(c);
            });
        }
    }

    synchronized void updateProject(Long id, Consumer<ScriptProject> change) {
        projects.findById(id).ifPresent(p -> {
            change.accept(p);
            projects.save(p);
        });
    }

    @PreDestroy
    void shutdown() {
        pool.shutdown(); // không ngắt luồng: ngắt lúc đang ghi có thể làm hỏng file H2 (AppStopper đã chờ việc dừng)
    }
}
