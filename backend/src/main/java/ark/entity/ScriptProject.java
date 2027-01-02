package ark.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Một kịch bản Seedance nhập từ Excel (vd. "KICH BAN SEEDANCE S11_11.xlsx") và cấu hình chạy hàng loạt.
 * DRAFT = chưa chạy, RUNNING = đang tự gửi clip, PAUSED = dừng (có lý do), DONE = mọi clip đã xong.
 */
@Entity
// Chỉ ghi cột đã đổi: lưu một bản đọc cũ không đè trạng thái / taskId bộ chạy vừa ghi (25/12/2026)
@org.hibernate.annotations.DynamicUpdate
@Table(name = "script_project")
@Getter
@Setter
@NoArgsConstructor
public class ScriptProject {
    public enum Status { DRAFT, RUNNING, PAUSED, DONE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    /** Tên file Excel đã nhập lần gần nhất. */
    @Column(length = 300)
    private String sourceFile;

    /** Thư mục con trong output/videos chứa video của dự án. */
    @Column(nullable = false, length = 120)
    private String folder;

    @Column(nullable = false, length = 80)
    private String model;

    @Column(nullable = false, length = 10)
    private String resolution;

    @Column(nullable = false, length = 10)
    private String ratio;

    private boolean generateAudio = true;

    /** Model Seedream dùng để tạo ảnh tham chiếu. */
    @Column(length = 80)
    private String imageModel;

    @Column(length = 20)
    private String imageSize;

    /** Model ngôn ngữ (Dola-Seed) viết prompt ảnh tham chiếu. null = mặc định. */
    @Column(length = 80)
    private String promptModel;

    public String getPromptModel() {
        return promptModel == null ? ark.integration.byteplus.Models.DEFAULT_TEXT_MODEL : promptModel;
    }

    /** true = ảnh AI tạo xong được duyệt luôn (không qua bước chờ duyệt). null = false. */
    private Boolean autoApproveImages;

    public boolean isAutoApproveImages() {
        return Boolean.TRUE.equals(autoApproveImages);
    }

    /** Nơi lưu ảnh tham chiếu đã duyệt: PROJECT = chỉ output/assets/&lt;dự án&gt;; FOLDER = chép thêm vào refSaveDir. */
    @Column(length = 10)
    private String refSaveMode;

    /** Thư mục riêng trên máy (FOLDER): ảnh chép vào &lt;thư mục&gt;/NHAN VAT|BOI CANH|DAO CU|KHAC/&lt;MÃ&gt;.&lt;đuôi&gt;. */
    @Column(length = 500)
    private String refSaveDir;

    public String getRefSaveMode() {
        return refSaveMode == null ? "PROJECT" : refSaveMode;
    }

    /**
     * true = dự án đang chạy chỉ các clip đã chọn (ScriptClip.runSelected) – bấm chạy 1 clip / 1 cảnh không kéo theo cả kịch bản.
     * false / null = chạy mọi clip chờ.
     */
    private Boolean onlySelected;

    public boolean isOnlySelected() {
        return Boolean.TRUE.equals(onlySelected);
    }

    /** Nguồn tạo video: BYTEPLUS (ModelArk, mặc định), BOTSD (botsd.pro) hoặc API888 (888api.xin). null = BYTEPLUS. */
    @Column(length = 10)
    private String provider;

    public String getProvider() {
        return provider == null ? "BYTEPLUS" : provider;
    }

    public boolean isBotsd() {
        return "BOTSD".equals(provider);
    }

    public boolean isApi888() {
        return "API888".equals(provider);
    }

    public boolean isBoyesir() {
        return "BOYESIR".equals(provider);
    }

    /** 1Route (1route.dev) – video Seedance qua video.1route.dev. */
    public boolean isOneRoute() {
        return "ONEROUTE".equals(provider);
    }

    /** Model video 1Route (vd seedance-2.0-mini-720p). null = model mặc định. */
    @Column(length = 80)
    private String onerouteModel;

    public String getOnerouteModel() {
        return onerouteModel == null || onerouteModel.isBlank() ? ark.service.oneroute.OneRouteService.DEFAULT_VIDEO_MODEL : onerouteModel;
    }

    /** Vipprompt / 狼帧 (vipprompt.cn) – video Seedance / HappyWan / Kling… qua vipprompt.cn/v1/videos. */
    public boolean isVipprompt() {
        return "VIPPROMPT".equals(provider);
    }

    /** Mã model video Vipprompt (vd Lz-sd-2.5-官KEY – có chữ Hán, giữ nguyên từng ký tự). null = model mặc định. */
    @Column(length = 120)
    private String vippromptModel;

    public String getVippromptModel() {
        return vippromptModel == null || vippromptModel.isBlank() ? ark.service.vipprompt.VippromptService.DEFAULT_VIDEO_MODEL : vippromptModel;
    }

    /** Độ phân giải gửi Vipprompt (480P / 720P / 1080P / 2K / 2160P – theo model). null = 720P hoặc mức thấp nhất model nhận. */
    @Column(length = 10)
    private String vippromptResolution;

    /** Muse (muse.ai) bằng tài khoản Muse của người dùng – app điều khiển Chrome riêng. */
    public boolean isMuse() {
        return "MUSE".equals(provider);
    }

    /** Model boyesir.com (vd nd-seedance-2.0-720p). null = model mặc định. */
    @Column(length = 120)
    private String boyesirModel;

    public String getBoyesirModel() {
        return boyesirModel == null || boyesirModel.isBlank() ? ark.service.BoyesirService.DEFAULT_MODEL : boyesirModel;
    }

    /** Độ phân giải gửi boyesir (480p / 720p / 1080p / 2k / 4k – theo model). null = mức đầu tiên model nhận. */
    @Column(length = 10)
    private String boyesirResolution;

    /** Nguồn gửi ảnh thẳng từ máy (không cần Virtual Portrait / không bị chặn mặt người kiểu BytePlus). */
    public boolean sendsRawImages() {
        return isBotsd() || isApi888() || isBoyesir() || isOneRoute() || isVipprompt() || isMuse() || isVeo(); // Veo: engine tự tải file ảnh lên Google Flow
    }

    /**
     * Dự án theo thư mục: đường dẫn thư mục dự án (vd ...\KET QUA - IDE 21). App đọc Excel ngay trong thư mục, không cần nhập.
     * null = dự án nhập Excel kiểu cũ.
     */
    @Column(length = 1000)
    private String rootDir;

    /** Dự án theo thư mục: thư mục con lấy ảnh tham chiếu (tên, vd "Ảnh tham chiếu"). null = tự nhận. */
    @Column(length = 200)
    private String refFolder;

    /** Dự án theo thư mục: thư mục con lưu video (tên, vd "phim", "Videos"). null = tự nhận (ưu tiên "phim", rồi "Video…"). */
    @Column(length = 200)
    private String videoFolder;

    /** File Excel đã chọn trong thư mục dự án (tên file, tương đối với rootDir): cảnh / ảnh tham chiếu / thoại. */
    @Column(length = 300)
    private String sceneFile;
    @Column(length = 300)
    private String refFile;
    @Column(length = 300)
    private String voiceFile;

    /** Lần mở / quét gần nhất (danh sách dự án gần đây). */
    private java.time.Instant lastOpenedAt;

    public boolean isFolderProject() {
        return rootDir != null && !rootDir.isBlank();
    }

    /** Asset group Virtual Portrait riêng của dự án (app tự tạo khi đẩy ảnh lần đầu). null = chưa có. */
    @Column(length = 80)
    private String vpGroupId;

    /** Model 888API (vd seedance2.0-933-c5-fast). null = model mặc định. */
    @Column(length = 80)
    private String api888Model;

    public String getApi888Model() {
        return api888Model == null || api888Model.isBlank() ? ark.service.Api888Service.DEFAULT_MODEL : api888Model;
    }

    /** Model BOTSD: sd20, sd25, sd25hd, muse. null = sd25. */
    @Column(length = 10)
    private String botsdModel;

    public String getBotsdModel() {
        return botsdModel == null ? "sd25" : botsdModel;
    }

    /** Độ phân giải BOTSD: original, 1080p, 4k. null = original. */
    @Column(length = 10)
    private String botsdResolution;

    public String getBotsdResolution() {
        return botsdResolution == null ? "original" : botsdResolution;
    }

    /** Chế độ người thật BOTSD: OFF, BASIC (realPersonMode), DEEP (realPersonDeepMode). null = OFF. */
    @Column(length = 10)
    private String botsdRealPerson;

    public String getBotsdRealPerson() {
        return botsdRealPerson == null ? "OFF" : botsdRealPerson;
    }

    // ---------- Veo (engine Vidora) ----------

    /** Nền tảng tạo video của dự án: SEEDANCE (mặc định, nguồn theo provider) hoặc VEO (Google Flow qua engine Vidora). */
    @Column(length = 10)
    private String engine;

    public String getEngine() {
        return engine == null ? "SEEDANCE" : engine;
    }

    public boolean isVeo() {
        return "VEO".equals(engine);
    }

    /** Model Veo: veo_3_lite, veo_3_1_t2v_lite_low_priority, omi-1.2. null = veo_3_lite. */
    @Column(length = 60)
    private String veoModel;

    public String getVeoModel() {
        return veoModel == null || veoModel.isBlank() ? ark.service.veo.VeoModels.DEFAULT_MODEL : veoModel;
    }

    /** Tài khoản Google Flow dùng cho dự án (tên, ngăn bằng dấu phẩy). null / trống = mọi tài khoản Pro / Ultra. */
    @Column(length = 1000)
    private String veoAccounts;

    /** Model ảnh Banana trên Google Flow tạo ảnh tham chiếu cho dự án Veo: banana-2.1, banana-pro, banana-2-lite. null = banana-2.1. */
    @Column(length = 30)
    private String veoImageModel;

    public String getVeoImageModel() {
        return veoImageModel == null || veoImageModel.isBlank() ? ark.integration.flow.FlowImageRequests.defaultModel() : veoImageModel;
    }

    /** Veo không làm được clip → tự chuyển clip đó sang Seedance (nguồn = provider). Chỉ khi người dùng bật; null = tắt. */
    private Boolean veoFallback;

    public boolean isVeoFallback() {
        return Boolean.TRUE.equals(veoFallback);
    }

    /** Luồng tạo VIDEO: số clip gửi song song tối đa. */
    private int maxParallel = 3;

    /** Chặn cả giá trị quá mức đã lưu từ bản cũ (giới hạn khớp ScriptProjectUpdateRequest). */
    public int getMaxParallel() {
        return Math.max(1, Math.min(999, maxParallel));
    }

    /** Luồng tạo ẢNH tham chiếu: số ảnh tạo cùng lúc. null = dự án cũ, dùng chung số luồng video như trước. */
    private Integer imageParallel;

    public int getImageParallel() {
        return imageParallel != null && imageParallel > 0 ? Math.min(999, imageParallel) : getMaxParallel();
    }

    /** Người dùng đã đặt riêng luồng ảnh (khác với dự án cũ dùng chung luồng video). */
    public boolean hasImageParallel() {
        return imageParallel != null && imageParallel > 0;
    }

    /** Số lần thử lại khi lỗi tạm thời (mạng, 5xx…). */
    private int maxAttempts = 3;

    public int getMaxAttempts() {
        return Math.max(1, Math.min(10, maxAttempts));
    }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.DRAFT;

    @Column(length = 500)
    private String pausedReason;

    public void setPausedReason(String reason) {
        this.pausedReason = reason == null || reason.length() <= 500 ? reason : reason.substring(0, 497) + "…";
    }

    /** Bị BytePlus giới hạn tốc độ (429) → tạm ngừng gửi clip mới đến thời điểm này. */
    private Instant cooldownUntil;

    @Column(nullable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
