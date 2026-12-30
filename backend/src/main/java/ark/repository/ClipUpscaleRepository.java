package ark.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import ark.entity.ClipUpscale;
import ark.entity.ScriptClip;

@Repository
public interface ClipUpscaleRepository extends JpaRepository<ClipUpscale, Long> {
    List<ClipUpscale> findByClipIdIn(Collection<Long> clipIds);

    List<ClipUpscale> findByStatusOrderByQueuedAtAsc(ClipUpscale.Status status);

    long countByStatus(ClipUpscale.Status status);

    List<ClipUpscale> findByProjectIdAndStatus(Long projectId, ClipUpscale.Status status);

    /**
     * Clip xong (có video) sau mốc {@code since} mà video hiện tại chưa được nâng 4K (chưa có dòng, hoặc dòng ứng với file cũ).
     * Clip xếp hàng bằng tay không cần mốc – lấy riêng bằng {@link #findByStatusOrderByQueuedAtAsc}.
     */
    @Query("select c from ScriptClip c where c.status = :ok and c.fileId is not null and c.finishedAt >= :since "
            + "and not exists (select u from ClipUpscale u where u.clipId = c.id and u.sourceFileId = c.fileId) "
            + "order by c.finishedAt asc")
    List<ScriptClip> autoCandidates(ScriptClip.Status ok, java.time.Instant since, org.springframework.data.domain.Pageable page);
}
