package ark.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** History of background jobs (generation, asset push, download). Live logs are kept in memory while running. */
@Entity
@Table(name = "job", indexes = @Index(name = "ix_job_created", columnList = "createdAt"))
@Getter
@Setter
@NoArgsConstructor
public class JobRecord {
    /** {@link #type} của job tạo video – loại duy nhất có mã việc để hỏi lại sau khi app dừng. */
    public static final String VIDEO = "video";

    public enum Status { RUNNING, SUCCEEDED, FAILED, CANCELLED }

    @Id
    @Column(length = 20)
    private String id;

    @Column(nullable = false, length = 30)
    private String type;

    @Column(nullable = false, length = 300)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Status status;

    @Column(length = 80)
    private String taskId;

    /** Có thể đã tính tiền mà chưa có kết quả (ghi TRƯỚC khi gửi, xóa khi biết kết quả). null = false. */
    private Boolean maybePaid;

    /** Nhà cung cấp (PaidAsk.Via), model và prompt của lượt tạo ảnh / video. null = việc khác. */
    @Column(length = 20)
    private String provider;
    @Column(length = 120)
    private String model;
    @Lob
    @Column(columnDefinition = "CLOB")
    private String prompt;

    /** Ảnh đã tạo xong (đã tính tiền) mà chưa tải về: mỗi dòng một link. */
    @Lob
    @Column(columnDefinition = "CLOB")
    private String links;

    public boolean hasLinks() {
        return links != null && !links.isBlank();
    }

    @Column(length = 2000)
    private String error;

    /** Comma separated GeneratedFile ids produced by the job. */
    @Column(length = 1000)
    private String fileIds;

    @Lob
    @Column(columnDefinition = "CLOB")
    private String logs;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant finishedAt;
}
