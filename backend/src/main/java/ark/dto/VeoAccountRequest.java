package ark.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Thêm (POST) / sửa (PUT) tài khoản Veo. Khi sửa: null = giữ nguyên; cookie null / trống = giữ cookie cũ. */
@Data
public class VeoAccountRequest {
    @Size(min = 1, max = 80, message = "Tên tài khoản 1–80 ký tự")
    @Pattern(regexp = "[^,]*", message = "Tên tài khoản không được có dấu phẩy")
    private String name;

    @Pattern(regexp = "PRO|ULTRA|FREE", message = "Loại tài khoản phải là PRO, ULTRA hoặc FREE")
    private String type;

    @Size(max = 100_000, message = "Cookie quá dài")
    private String cookie;

    @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
    private String note;

    private Boolean disabled;
}
