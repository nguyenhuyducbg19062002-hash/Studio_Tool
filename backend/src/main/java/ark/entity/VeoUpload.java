package ark.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Ảnh tham chiếu đã tải lên project Flow của một tài khoản (không tải lại cùng nội dung ảnh). */
@Entity
@Table(name = "veo_upload", indexes = @Index(name = "ux_veo_upload", columnList = "accountId, projectId, digest", unique = true))
@Getter
@Setter
@NoArgsConstructor
public class VeoUpload {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long accountId;

    @Column(nullable = false, length = 80)
    private String projectId;

    /** sha-256 nội dung file ảnh. */
    @Column(nullable = false, length = 64)
    private String digest;

    @Column(nullable = false, length = 200)
    private String mediaId;

    private Instant createdAt = Instant.now();
}
