package ark.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ark.entity.VeoUpload;

@Repository
public interface VeoUploadRepository extends JpaRepository<VeoUpload, Long> {
    Optional<VeoUpload> findFirstByAccountIdAndProjectIdAndDigest(Long accountId, String projectId, String digest);
}
