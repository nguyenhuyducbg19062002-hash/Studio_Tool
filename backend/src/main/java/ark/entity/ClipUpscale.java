package ark.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Trạng thái nâng 4K của một clip kịch bản (30/12/2026). Bảng riêng, không nằm trong {@link ScriptClip}: bộ chạy video lưu
 * clip liên tục, tách ra để hai bên không ghi đè nhau. Khoá = id clip.
 * <p>
 * {@code sourceFileId} = file video đã (đang) nâng; clip tạo lại ra file mới (fileId khác) thì được nâng lại.
 */
@Entity
@Table(name = "clip_upscale", indexes = {
        @Index(name = "ix_clip_upscale_status", columnList = "status"),
        @Index(name = "ix_clip_upscale_project", columnList = "projectId")
})
@Getter
@Setter
@NoArgsConstructor
public class ClipUpscale {
    public enum Status { QUEUED, RUNNING, DONE, FAILED }

    @Id
    private Long clipId;

    private Long projectId;

    /** File video gốc (GeneratedFile.id) đã đưa đi nâng – null khi xếp hàng bằng tay mà chưa chạy. */
    private Long sourceFileId;

    @Enumerated(EnumType.STRING)
    private Status status;

    /** Chế độ đã dùng: FAST / QUALITY / SEEDVR2. */
    private String engine;

    /** Đường dẫn đầy đủ file 4K. */
    @Column(length = 1000)
    private String outPath;

    @Column(length = 2000)
    private String error;

    private Instant queuedAt;
    private Instant startedAt;
    private Instant finishedAt;

    public ClipUpscale(Long clipId, Long projectId) {
        this.clipId = clipId;
        this.projectId = projectId;
    }
}
