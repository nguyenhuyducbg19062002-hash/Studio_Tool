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

    @Size(max = 200, message = "Email tối đa 200 ký tự")
    private String email;

    /** Mật khẩu Google (để tự điền khi đăng nhập). null = giữ nguyên, "" = xoá. */
    @Size(max = 200, message = "Mật khẩu quá dài")
    private String password;

    /** Khoá bí mật 2FA (base32, Google Authenticator). null = giữ nguyên, "" = xoá. */
    @Size(max = 200, message = "Khoá 2FA quá dài")
    @Pattern(regexp = "^$|[A-Za-z2-7=\\s-]+", message = "Khoá 2FA phải là chuỗi base32 (A–Z, 2–7)")
    private String twoFactorSecret;
}
