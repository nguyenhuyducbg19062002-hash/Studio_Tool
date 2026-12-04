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
 * Tài khoản Google Flow dùng tạo video Veo. Cookie KHÔNG nằm trong DB: lưu file riêng (VeoCookieStore), API không trả ra.
 * Loại PRO / ULTRA chạy được Veo; FREE chỉ để nhập cho đủ (không dùng tạo video).
 */
@Entity
@Table(name = "veo_account")
@Getter
@Setter
@NoArgsConstructor
public class VeoAccount {
    public enum Type { PRO, ULTRA, FREE }

    /** UNKNOWN = chưa kiểm tra; ACTIVE = cookie còn đăng nhập; EXPIRED = hết phiên, cần đăng nhập lại / dán cookie mới. */
    public enum Status { UNKNOWN, ACTIVE, EXPIRED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Type type = Type.PRO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.UNKNOWN;

    /** Không dùng tài khoản này khi chạy (vẫn giữ). null = đang dùng. */
    private Boolean disabled;

    public boolean isDisabled() {
        return Boolean.TRUE.equals(disabled);
    }

    /** Project Flow app tạo cho tài khoản (bước 2). */
    @Column(length = 80)
    private String projectId;

    /** Tiền tố đường dẫn Flow của tài khoản (vd /u/1 khi đăng nhập nhiều tài khoản Google). */
    @Column(length = 40)
    private String userPrefix;

    /** Credit còn lại lần kiểm tra gần nhất. */
    private Integer credits;

    /** Lúc Google đặt lại credit (theo Flow); null = không rõ. */
    private java.time.Instant creditsResetAt;

    @Column(length = 500)
    private String note;

    /** Email Google để app tự điền khi đăng nhập (mật khẩu / khoá 2FA lưu file riêng, không vào DB). */
    @Column(length = 200)
    private String email;

    /** Lỗi lần kiểm tra / chạy gần nhất. */
    @Column(length = 1000)
    private String lastError;

    public void setLastError(String e) {
        this.lastError = e == null || e.length() <= 1000 ? e : e.substring(0, 997) + "…";
    }

    private Instant lastCheckedAt;

    @Column(nullable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
