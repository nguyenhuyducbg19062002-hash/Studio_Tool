package ark.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import ark.entity.JobRecord;

@Repository
public interface JobRecordRepository extends JpaRepository<JobRecord, String> {

    /** Lúc mở app: job chưa xong mà không có mã việc video để hỏi lại thì không thể xong được nữa. */
    @Modifying
    @Transactional
    @Query("update JobRecord j set j.status = CANCELLED, j.error = :error "
            + "where j.status = RUNNING and (j.taskId is null or j.type <> '" + JobRecord.VIDEO + "')")
    int cancelInterrupted(@Param("error") String error);

    java.util.List<JobRecord> findByStatusAndTypeAndTaskIdNotNull(JobRecord.Status status, String type);
}
