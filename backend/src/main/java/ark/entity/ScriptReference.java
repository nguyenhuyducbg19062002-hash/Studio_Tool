package ark.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Mã ảnh tham chiếu trong kịch bản (CHAR_YVO_NAVYTEE_01, LOC_01_UNIGATE, PROP_01_BACKPACK…)
 * và file ảnh trong thư viện được gán cho mã đó.
 */
@Entity
// Chỉ ghi cột đã đổi: lưu một bản đọc cũ không đè trạng thái / taskId bộ chạy vừa ghi (25/12/2026)
@org.hibernate.annotations.DynamicUpdate
@Table(name = "script_reference", indexes = {
        @Index(name = "ux_script_ref_code", columnList = "projectId, code", unique = true),
        @Index(name = "ix_script_ref_image_status", columnList = "imageStatus") // bộ tạo ảnh tìm ảnh PENDING mỗi 1,5 giây
})
@Getter
@Setter
@NoArgsConstructor
public class ScriptReference {
    public enum Kind { CHARACTER, LOCATION, PROP, OTHER }

    /**
     * Trạng thái tạo ảnh tự động bằng Seedream:
     * PENDING → GENERATING → REVIEW (ảnh mới nằm ở thư mục chờ duyệt) → SUCCEEDED khi người dùng duyệt.
     */
    public enum ImageStatus { NONE, PENDING, GENERATING, REVIEW, SUCCEEDED, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long projectId;

    @Column(nullable = false, length = 100)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Kind kind = Kind.OTHER;

    @Column(length = 300)
    private String name;

    @Column(length = 2000)
    private String description;

    /** GeneratedFile.id của ảnh đã gán (null = còn thiếu). */
    private Long fileId;

    /** Ảnh AI vừa tạo, đang chờ duyệt (output/assets/&lt;dự án&gt;/_cho-duyet/…) – chưa dùng cho clip. */
    private Long pendingFileId;

    /** Prompt tạo ảnh (tự sinh từ mô tả trong Excel, người dùng sửa được). */
    @Lob
    @Column(columnDefinition = "CLOB")
    private String imagePrompt;

    /** true = người dùng đã sửa prompt → nhập lại Excel không ghi đè. */
    private Boolean promptEdited;

    /**
     * Ảnh mặt (GeneratedFile.id) người dùng chọn cho ảnh chính của nhân vật (không có identityCode): tạo ảnh AI dùng khuôn mặt
     * này. Trang phục (có identityCode) luôn lấy mặt từ ảnh chính đã duyệt, không dùng trường này. Như "Ảnh mặt" của Vidora.
     */
    private Long faceFileId;

    /** Nhân vật đổi trang phục: mã ảnh bộ đầu tiên, dùng làm tham chiếu khuôn mặt khi tạo ảnh. */
    @Column(length = 100)
    private String identityCode;

    @Enumerated(EnumType.STRING)
    @Column(length = 12)
    private ImageStatus imageStatus = ImageStatus.NONE;

    @Column(length = 2000)
    private String imageError;

    /** Job tạo ảnh đang chờ ở nhà cung cấp (ImageJobMemo) – thử lại thì theo dõi tiếp, không gửi job mới. */
    @Column(length = 400)
    private String remoteJob;

    /** Đang gửi dở mà chưa có mã việc; còn giá trị lúc mở app = app chết giữa chừng, không chắc nhà cung cấp đã nhận. */
    private java.time.Instant sendingAt;

    private Integer imageAttempt;

    /** BytePlus từ chối ảnh này (vd mặt người thật) → clip dùng mã này đứng chờ tới khi đổi ảnh / đẩy Virtual Portrait. */
    @Column(length = 1000)
    private String blockedReason;

    public boolean isPromptEdited() {
        return Boolean.TRUE.equals(promptEdited);
    }

    public int getImageAttempt() {
        return imageAttempt == null ? 0 : imageAttempt;
    }

    /**
     * Ảnh đầu vào theo thứ tự (cột "ID reference" của reference-prompts.xlsx PAM Seedance, 18/12/2026), cách nhau dấu phẩy:
     * ảnh 1, ảnh 2… của prompt. Mã này chỉ tạo khi mọi ảnh đầu vào đã có và đã duyệt (tạo theo đợt: nhân vật / đạo cụ → ảnh 3D
     * không gian → góc chính → góc phụ → ảnh góc quay). Có trường này thì không dùng identityCode / ảnh mặt khi tạo ảnh.
     */
    @Column(length = 2000)
    private String inputCodes;

    /** Danh sách mã ảnh đầu vào (rỗng nếu không có). */
    public java.util.List<String> inputList() {
        if (inputCodes == null || inputCodes.isBlank()) return java.util.List.of();
        return java.util.Arrays.stream(inputCodes.split("[,;]")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    /** Bước trung gian của bảng địa điểm / ảnh góc quay PAM (mã có dấu chấm: LOC-X.space, LOC-X.primary, LOC-X.cam-…): tự duyệt. */
    public boolean isPipelineStep() {
        return code != null && code.indexOf('.') > 0;
    }

    /**
     * Sơ đồ vị trí máy PAM (LOC-X.cam-….plan, 18/12/2026): PAM vẽ bằng code và giao sẵn file trong "Ảnh tham chiếu" — không bao
     * giờ tạo bằng AI; là ảnh đầu vào số 4 của ảnh góc quay.
     */
    public boolean isPamPlan() {
        return code != null && code.toLowerCase(java.util.Locale.ROOT).endsWith(".plan");
    }

    /** Ảnh góc quay PAM (LOC-X.view-…, LOC-X.cam-…; không phải sơ đồ .plan): luôn làm từ mô hình 3D + sơ đồ máy + góc chính/phụ. */
    public boolean isPamCameraView() {
        return code != null && !isPamPlan() && code.matches("(?i).+\\.(view|cam)-[0-9a-f]{6}");
    }

    public ImageStatus getImageStatus() {
        return imageStatus == null ? ImageStatus.NONE : imageStatus;
    }

    /** Đang tạo / chờ duyệt ảnh mới → ảnh cũ (nếu có) không được dùng cho clip. */
    public boolean isAwaitingImage() {
        ImageStatus s = getImageStatus();
        return s == ImageStatus.PENDING || s == ImageStatus.GENERATING || s == ImageStatus.REVIEW;
    }

    public static Kind kindOf(String code) {
        // CHAR_YVO_NAVYTEE_01 (Excel kịch bản cũ) hoặc CHAR-DANIEL-1 (bộ file "KET QUA": all-video-prompts.xlsx…)
        if (code.startsWith("CHAR_") || code.startsWith("CHAR-")) return Kind.CHARACTER;
        if (code.startsWith("LOC_") || code.startsWith("LOC-")) return Kind.LOCATION;
        if (code.startsWith("PROP_") || code.startsWith("PROP-")) return Kind.PROP;
        return Kind.OTHER;
    }

    /** Lần tạo trước không rõ nhà cung cấp đã tạo (và tính tiền) chưa. */
    public boolean maybeSent() {
        return sendingAt != null && imageStatus == ImageStatus.FAILED;
    }
}
