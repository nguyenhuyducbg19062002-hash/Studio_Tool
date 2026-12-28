package ark.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** PUT /api/v1/script-projects/{id} – null = giữ nguyên. */
@Data
public class ScriptProjectUpdateRequest {
    @Size(min = 1, max = 200, message = "Tên dự án 1–200 ký tự")
    private String name;

    private String model;

    @Pattern(regexp = "480p|720p|1080p|4k", message = "Độ phân giải không hợp lệ")
    private String resolution;

    @Pattern(regexp = "adaptive|16:9|9:16|1:1|4:3|3:4|21:9", message = "Tỉ lệ khung không hợp lệ")
    private String ratio;

    private Boolean generateAudio;

    /** Model Seedream tạo ảnh tham chiếu. */
    private String imageModel;

    @Pattern(regexp = "^[0-9A-Za-z.x]{1,20}$", message = "Kích thước ảnh không hợp lệ")
    private String imageSize;

    /** Model ngôn ngữ viết prompt ảnh. */
    private String promptModel;

    /** true = ảnh AI tạo xong được duyệt luôn, không qua mục chờ duyệt. */
    private Boolean autoApproveImages;

    @Pattern(regexp = "PROJECT|FOLDER", message = "Nơi lưu ảnh không hợp lệ")
    private String refSaveMode;

    @Size(max = 500, message = "Đường dẫn thư mục tối đa 500 ký tự")
    private String refSaveDir;

    @Pattern(regexp = "BYTEPLUS|BOTSD|API888|BOYESIR|ONEROUTE|VIPPROMPT|MUSE", message = "Nguồn tạo video không hợp lệ")
    private String provider;

    @Size(max = 80, message = "Mã model 888API tối đa 80 ký tự")
    @Pattern(regexp = "[^\s/?#]*", message = "Mã model 888API không hợp lệ")
    private String api888Model;

    @Size(max = 120, message = "Mã model boyesir tối đa 120 ký tự")
    @Pattern(regexp = "[^\s/?#]*", message = "Mã model boyesir không hợp lệ")
    private String boyesirModel;

    @Pattern(regexp = "|480p|540p|720p|768p|1080p|2k|4k", message = "Độ phân giải boyesir không hợp lệ")
    private String boyesirResolution;

    @Size(max = 80, message = "Mã model 1Route tối đa 80 ký tự")
    @Pattern(regexp = "[^\s/?#]*", message = "Mã model 1Route không hợp lệ")
    private String onerouteModel;

    @Size(max = 120, message = "Mã model Vipprompt tối đa 120 ký tự")
    private String vippromptModel;

    @Pattern(regexp = "|[0-9]{3,4}P|2K|4K", message = "Độ phân giải Vipprompt không hợp lệ")
    private String vippromptResolution;

    @Pattern(regexp = "sd20|sd25|sd25hd|muse|musevideo2", message = "Model BOTSD không hợp lệ")
    private String botsdModel;

    @Pattern(regexp = "original|1080p|4k", message = "Độ phân giải BOTSD không hợp lệ")
    private String botsdResolution;

    @Pattern(regexp = "OFF|BASIC|DEEP", message = "Chế độ người thật không hợp lệ")
    private String botsdRealPerson;

    @Pattern(regexp = "SEEDANCE|VEO", message = "Nền tảng video không hợp lệ")
    private String engine;

    @Pattern(regexp = "veo_3_lite|veo_3_1_t2v_lite_low_priority|omi-1.2", message = "Model Veo không hợp lệ")
    private String veoModel;

    /** Tên tài khoản Google Flow, ngăn bằng dấu phẩy; chuỗi rỗng = mọi tài khoản Pro / Ultra. */
    @Size(max = 1000, message = "Danh sách tài khoản Veo quá dài")
    private String veoAccounts;

    @Pattern(regexp = "banana-2\\.1|banana-pro|banana-2-lite", message = "Model ảnh Google Flow không hợp lệ")
    private String veoImageModel;

    /** Veo lỗi thì tự chuyển clip sang Seedance. */
    private Boolean veoFallback;

    /** Thư mục con lấy ảnh tham chiếu ("" = tự nhận). */
    @Size(max = 200)
    @Pattern(regexp = "[^\\\\/:*?\"<>|]*", message = "Tên thư mục không hợp lệ")
    private String refFolder;

    /** Thư mục con lưu video ("" = tự nhận: phim / Videos). */
    @Size(max = 200)
    @Pattern(regexp = "[^\\\\/:*?\"<>|]*", message = "Tên thư mục không hợp lệ")
    private String videoFolder;

    @Min(value = 1, message = "Chạy song song tối thiểu 1")
    @Max(value = 999, message = "Chạy song song tối đa 999")
    private Integer maxParallel;

    @Min(value = 1, message = "Luồng tạo ảnh tối thiểu 1")
    @Max(value = 999, message = "Luồng tạo ảnh tối đa 999")
    private Integer imageParallel;

    @Min(value = 1, message = "Số lần thử tối thiểu 1")
    @Max(value = 10, message = "Số lần thử tối đa 10")
    private Integer maxAttempts;
}
