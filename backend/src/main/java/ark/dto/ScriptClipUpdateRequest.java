package ark.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** PUT /api/v1/script-clips/{id} – sửa prompt / thời lượng / ảnh tham chiếu; run = true thì đưa vào hàng đợi chạy ngay. */
@Data
public class ScriptClipUpdateRequest {
    @NotBlank(message = "Prompt không được trống")
    @Size(max = 12000, message = "Prompt tối đa 12000 ký tự")
    private String prompt;

    @Min(value = 4, message = "Thời lượng tối thiểu 4 giây")
    @Max(value = 30, message = "Thời lượng tối đa 30 giây")
    private Integer duration;

    private boolean run;

    /** Người dùng đã xác nhận gửi mới dù có thể trả tiền lần nữa. */
    private boolean payAgain;

    /** Mã ảnh tham chiếu theo thứ tự Ảnh 1, 2…; null = giữ nguyên. Mã chưa có trong dự án được thêm vào tab Ảnh tham chiếu. */
    @Size(max = 30, message = "Tối đa 30 ảnh tham chiếu mỗi clip")
    private java.util.List<String> refCodes;

    /** true = bỏ bản sửa tay, lấy lại prompt trong Excel lần nhập gần nhất. */
    private Boolean useExcelPrompt;
}
