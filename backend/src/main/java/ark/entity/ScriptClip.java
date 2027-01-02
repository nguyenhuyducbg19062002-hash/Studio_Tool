package ark.entity;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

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
 * Một clip (một dòng của sheet KỊCH BẢN) = một video Seedance.
 * PENDING → GENERATING → SUCCEEDED, hoặc FAILED / CANCELLED. Lỗi tạm thời được đưa lại PENDING cho tới maxAttempts.
 */
@Entity
// Chỉ ghi cột đã đổi: lưu một bản đọc cũ không đè trạng thái / taskId bộ chạy vừa ghi (25/12/2026)
@org.hibernate.annotations.DynamicUpdate
@Table(name = "script_clip", indexes = {
        @Index(name = "ux_script_clip_code", columnList = "projectId, code", unique = true),
        @Index(name = "ix_script_clip_status", columnList = "projectId, status"),
        @Index(name = "ix_script_clip_status_only", columnList = "status") // findByStatus(GENERATING) mỗi phút, không lọc dự án
})
@Getter
@Setter
@NoArgsConstructor
public class ScriptClip {
    public enum Status { PENDING, GENERATING, SUCCEEDED, FAILED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long projectId;

    /** Mã clip trong kịch bản: 001, 002, 019A… hoặc mã ghép nhiều cảnh như "EP03-S4-B+EP03-S5-A+EP04-S1-A". */
    @Column(nullable = false, length = 200)
    private String code;

    /** Thứ tự trong file Excel. */
    private int seq;

    @Column(length = 300)
    private String sceneTitle;

    @Column(length = 40)
    private String timecode;

    private int duration;

    /** Mã ảnh tham chiếu theo đúng thứ tự Image 1, Image 2… (phân cách bằng dấu phẩy). */
    @Column(length = 1000)
    private String refCodes;

    @Lob
    @Column(columnDefinition = "CLOB", nullable = false)
    private String prompt;

    @Lob
    @Column(columnDefinition = "CLOB")
    private String promptVi;

    @Lob
    @Column(columnDefinition = "CLOB")
    private String dialogue;

    @Column(length = 2000)
    private String note;

    /** Cảnh báo khi nhập (mã thiếu, nghi lỗi thay chữ…), mỗi dòng một cảnh báo. */
    @Column(length = 4000)
    private String warnings;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Status status = Status.PENDING;

    private int attempt;

    /** Clip nằm trong lượt "chỉ chạy clip đã chọn" của dự án (ScriptProject.onlySelected). null = false. */
    private Boolean runSelected;

    /** Người dùng đã sửa tay danh sách ảnh tham chiếu (ô Chi tiết clip) – quét lại Excel giữ nguyên, không ghi đè. null = false. */
    private Boolean refsEdited;

    public boolean isRefsEdited() {
        return Boolean.TRUE.equals(refsEdited);
    }

    /** Prompt đã sửa tay trong app (Lưu prompt / Làm lại kèm ghi chú) – nhập lại Excel giữ bản sửa tay. null = false. */
    private Boolean promptEdited;

    public boolean isPromptEdited() {
        return Boolean.TRUE.equals(promptEdited);
    }

    /** Prompt trong Excel lần nhập gần nhất khác bản đã sửa tay (null = không khác) – để người dùng chọn lấy lại. */
    @Lob
    @Column(columnDefinition = "CLOB")
    private String excelPrompt;

    /** Như {@link #excelPrompt} cho ảnh và thời lượng: Excel đã đổi nhưng clip đã trả tiền nên chưa áp. null = không khác. */
    @Column(length = 1000)
    private String excelRefCodes;
    private Integer excelDuration;

    /** Bỏ bản Excel đang chờ: người dùng vừa chọn gửi bản khác. Prompt sửa tay thì vẫn nhớ bản Excel để lấy lại. */
    public void dropExcel() {
        if (!isPromptEdited()) excelPrompt = null;
        excelRefCodes = null;
        excelDuration = null;
    }

    /** Clip mới giống hệt các clip đã trả tiền (mã) vừa biến mất khỏi Excel mà không đoán được cặp nào: hỏi trước khi gửi. null = không. */
    @Column(length = 300)
    private String twinOf;

    public boolean isTwin() {
        return twinOf != null && taskId == null && status != Status.SUCCEEDED && status != Status.GENERATING;
    }

    /** Gửi mới: dùng bản Excel mới nhất, trừ phần người dùng đã tự sửa. */
    public void applyExcel() {
        if (excelPrompt != null && !isPromptEdited()) {
            prompt = excelPrompt;
            excelPrompt = null;
        }
        if (excelRefCodes != null && !isRefsEdited()) refCodes = excelRefCodes;
        if (excelDuration != null) duration = excelDuration;
        excelRefCodes = null;
        excelDuration = null;
    }

    /** Lần nhập lại gần nhất không còn clip này trong Excel: không chạy nữa (giữ video đã có). null = false. */
    private Boolean removedFromSource;

    public boolean isRemovedFromSource() {
        return Boolean.TRUE.equals(removedFromSource);
    }

    public boolean isRunSelected() {
        return Boolean.TRUE.equals(runSelected);
    }

    /** Clip được yêu cầu làm lại có ưu tiên cao hơn. */
    private int runPriority;

    @Column(length = 80)
    private String taskId;

    /** Nguồn + model đã gửi lần gần nhất (hiện ở cột tiến độ để kiểm soát), vd "888API · seedance2.0-933". */
    @Column(length = 160)
    private String sentVia;

    /** Lúc bắt đầu gửi, xóa khi biết kết quả; còn giá trị mà không có mã việc = không chắc nhà cung cấp đã nhận ({@link #maybeSent}). */
    private java.time.Instant sendingAt;

    /** {@link #sendingAt} trước khi người dùng gắn task tìm thấy vào clip; còn giá trị = gỡ lại được nếu gắn nhầm. */
    private java.time.Instant attachedFrom;

    @Column(length = 2000)
    private String error;

    /**
     * Clip bị kiểm duyệt chặn: model ngôn ngữ phân tích bằng tiếng Việt (JSON: category, summary, issues[quote, vi, reason, fix],
     * fixedPrompt). Xoá khi chạy lại clip.
     */
    @Lob
    @Column(columnDefinition = "CLOB")
    private String blockAnalysis;

    /**
     * Nền tảng của riêng clip này: null = theo dự án; SEEDANCE = Veo đã không làm được nên clip chuyển sang Seedance.
     * Bấm làm lại clip thì xoá (thử Veo lại từ đầu).
     */
    @Column(length = 10)
    private String engine;

    /** Lý do clip chuyển từ Veo sang Seedance (hiện trên giao diện). */
    @Column(length = 1000)
    private String fallbackReason;

    public void setFallbackReason(String r) {
        this.fallbackReason = r == null || r.length() <= 1000 ? r : r.substring(0, 997) + "…";
    }

    /** Video kết quả (GeneratedFile.id). */
    private Long fileId;

    private Instant startedAt;
    private Instant finishedAt;

    /** Đã gửi mà không biết nhà cung cấp nhận chưa, cũng không có mã để hỏi: không được tự gửi lại. */
    public boolean maybeSent() {
        return taskId == null && sendingAt != null && status != Status.GENERATING && status != Status.SUCCEEDED;
    }

    /** Đã trả tiền hoặc có thể đã trả: có video, còn mã việc, hoặc chưa chắc. */
    public boolean paid() {
        return status == Status.SUCCEEDED || taskId != null || sendingAt != null;
    }

    /** Chạy hàng loạt không được gửi clip này: đã bỏ khỏi Excel và không còn việc nào để lấy về. */
    public boolean droppedFromExcel() {
        return isRemovedFromSource() && taskId == null;
    }

    /** Đã gửi (còn mã việc) mà chưa có video: bên kia có thể vẫn đang tạo / đã tính tiền. */
    public boolean sentAndUnfinished() {
        return taskId != null && status != Status.SUCCEEDED;
    }

    public List<String> refList() {
        return refCodes == null || refCodes.isBlank() ? List.of() : Arrays.asList(refCodes.split(","));
    }

    /**
     * Cảnh báo về dữ liệu (lấy từ Excel, không phụ thuộc model). Cảnh báo "N ảnh tham chiếu > tối đa …" do bản cũ lưu cứng
     * theo model lúc nhập bị bỏ qua: giới hạn của model giờ được tính theo model đang chọn trên màn hình.
     */
    public List<String> warningList() {
        if (warnings == null || warnings.isBlank()) return List.of();
        return Arrays.stream(warnings.split("\n")).filter(w -> !w.isBlank() && !MODEL_LIMIT.matcher(w).find()).toList();
    }

    private static final java.util.regex.Pattern MODEL_LIMIT = java.util.regex.Pattern.compile("^\\d+ ảnh tham chiếu > tối đa ");
}
