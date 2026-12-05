package com.jobhunter.repository;
import com.jobhunter.domain.ApplicationStatus;
import com.jobhunter.domain.JobEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface JobRepository extends JpaRepository<JobEntity, Long> {
    Optional<JobEntity> findByDedupKey(String dedupKey);
    Optional<JobEntity> findBySourceIdAndExternalId(Long sourceId, String externalId);
    List<JobEntity> findByStatusOrderByDiscoveredAtDesc(ApplicationStatus status);

    @Query("""
            SELECT j FROM JobEntity j
            WHERE (:status IS NULL OR j.status = :status)
              AND (:q IS NULL OR :q = '' OR LOWER(j.title) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(j.company) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(j.location) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY COALESCE(j.matchScore, -1) DESC,
                     CASE WHEN :indiaLocationBoost = true AND (
                         LOWER(COALESCE(j.location, '')) LIKE '%india%'
                         OR LOWER(COALESCE(j.location, '')) LIKE '%bengaluru%'
                         OR LOWER(COALESCE(j.location, '')) LIKE '%bangalore%'
                         OR LOWER(COALESCE(j.location, '')) LIKE '%hyderabad%'
                         OR LOWER(COALESCE(j.location, '')) LIKE '%pune%'
                         OR LOWER(COALESCE(j.location, '')) LIKE '%chennai%'
                         OR LOWER(COALESCE(j.location, '')) LIKE '%gurugram%'
                         OR LOWER(COALESCE(j.location, '')) LIKE '%gurgaon%'
                         OR LOWER(COALESCE(j.location, '')) LIKE '%worldwide%'
                         OR LOWER(COALESCE(j.location, '')) LIKE '%apac%'
                         OR UPPER(COALESCE(j.workMode, '')) = 'REMOTE'
                     ) THEN 0 ELSE 1 END,
                     j.discoveredAt DESC
            """)
    Page<JobEntity> searchJobs(@Param("status") ApplicationStatus status,
                               @Param("q") String q,
                               @Param("indiaLocationBoost") boolean indiaLocationBoost,
                               Pageable pageable);
}
