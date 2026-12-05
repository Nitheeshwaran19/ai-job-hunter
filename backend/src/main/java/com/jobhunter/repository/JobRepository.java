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
    Optional<JobEntity> findFirstByDedupKeyAndImportedByIsNull(String dedupKey);
    Optional<JobEntity> findByDedupKeyAndImportedById(String dedupKey, Long userId);
    long countByImportedByIsNull();
    long countByImportedById(Long userId);
    long countByStatusAndImportedByIsNull(ApplicationStatus status);
    long countByStatusAndImportedById(ApplicationStatus status, Long userId);
    Optional<JobEntity> findBySourceIdAndExternalId(Long sourceId, String externalId);
    List<JobEntity> findByStatusOrderByDiscoveredAtDesc(ApplicationStatus status);

    @Query(value = """
            SELECT j.* FROM jobs j
            WHERE (j.imported_by_user_id IS NULL OR j.imported_by_user_id = :userId)
              AND (:status = '' OR (j.status = :jobStatus AND NOT EXISTS (
                    SELECT m.id FROM job_match_results m
                    WHERE m.job_id = j.id AND m.user_id = :userId
              )) OR EXISTS (
                    SELECT m.id FROM job_match_results m
                    WHERE m.job_id = j.id AND m.user_id = :userId AND m.matching_status = :status
              ))
              AND (j.expires_at IS NULL OR j.expires_at > NOW())
              AND (:q = ''
                   OR POSITION(LOWER(:q) IN LOWER(j.title)) > 0
                   OR POSITION(LOWER(:q) IN LOWER(j.company)) > 0
                   OR POSITION(LOWER(:q) IN LOWER(COALESCE(j.location, ''))) > 0
                   OR (LENGTH(:q) >= 3 AND (
                       LOWER(j.title) % LOWER(:q) OR LOWER(:q) <% LOWER(j.title)
                       OR LOWER(j.company) % LOWER(:q) OR LOWER(:q) <% LOWER(j.company)
                       OR LOWER(COALESCE(j.location, '')) % LOWER(:q)
                       OR LOWER(:q) <% LOWER(COALESCE(j.location, ''))
                   )))
            ORDER BY CASE WHEN :q = '' THEN 0 ELSE GREATEST(
                         CASE WHEN POSITION(LOWER(:q) IN LOWER(j.title)) > 0 THEN 1.0 ELSE 0.0 END,
                         CASE WHEN POSITION(LOWER(:q) IN LOWER(j.company)) > 0 THEN 1.0 ELSE 0.0 END,
                         CASE WHEN POSITION(LOWER(:q) IN LOWER(COALESCE(j.location, ''))) > 0 THEN 1.0 ELSE 0.0 END,
                         similarity(LOWER(j.title), LOWER(:q)),
                         word_similarity(LOWER(:q), LOWER(j.title)),
                         similarity(LOWER(j.company), LOWER(:q)),
                         word_similarity(LOWER(:q), LOWER(j.company)),
                         similarity(LOWER(COALESCE(j.location, '')), LOWER(:q)),
                         word_similarity(LOWER(:q), LOWER(COALESCE(j.location, '')))
                     ) END DESC,
                     CASE WHEN :indiaLocationBoost = true THEN
                         CASE
                             WHEN LOWER(COALESCE(j.location, '')) ~* '(^|[^a-z])(agra|ahmedabad|aligarh|amritsar|anantapur|aurangabad|bangalore|bengaluru|belagavi|belgaum|bhagalpur|bhubaneswar|bhopal|bilaspur|chennai|coimbatore|dehradun|delhi|faridabad|ghaziabad|durgapur|guntur|gurgaon|gurugram|guwahati|gwalior|howrah|hubballi|hubli|hyderabad|hosur|indore|jaipur|jalandhar|jammu|jabalpur|jodhpur|kanpur|kannur|kakinada|kochi|cochin|kolhapur|kolkata|kottayam|kozhikode|calicut|lucknow|ludhiana|madurai|mangaluru|mangalore|mohali|mumbai|bombay|mysore|mysuru|nagpur|nashik|navi mumbai|nellore|noida|palakkad|panvel|patna|panchkula|puducherry|pondicherry|pune|prayagraj|raipur|rajahmundry|rajkot|ranchi|rourkela|siliguri|shimla|srinagar|salem|surat|thane|thiruvananthapuram|trivandrum|tiruchirappalli|trichy|tirunelveli|tirupati|tiruppur|udaipur|vadodara|baroda|varanasi|vellore|vijayawada|visakhapatnam|vizag|warangal|greater noida|new delhi|ncr)([^a-z]|$)' THEN 0
                             WHEN LOWER(COALESCE(j.location, '')) ~* '(^|[^a-z])india([^a-z]|$)'
                                  OR LOWER(COALESCE(j.location, '')) ~* '(^|[^a-z])(andhra pradesh|arunachal pradesh|assam|bihar|chhattisgarh|goa|gujarat|haryana|himachal pradesh|jharkhand|karnataka|kerala|madhya pradesh|maharashtra|manipur|meghalaya|mizoram|nagaland|odisha|punjab|rajasthan|sikkim|tamil nadu|telangana|tripura|uttar pradesh|uttarakhand|west bengal|andaman and nicobar islands|chandigarh|dadra and nagar haveli|daman and diu|delhi|jammu and kashmir|ladakh|lakshadweep|puducherry)([^a-z]|$)' THEN 1
                             WHEN LOWER(COALESCE(j.location, '')) LIKE '%worldwide%'
                                  OR LOWER(COALESCE(j.location, '')) LIKE '%apac%'
                                  OR LOWER(COALESCE(j.location, '')) LIKE '%global%'
                                  OR UPPER(COALESCE(j.work_mode, '')) = 'REMOTE' THEN 2
                             ELSE 3
                         END
                         ELSE 4
                     END ASC,
                     COALESCE((
                         SELECT MAX(m.match_score) FROM job_match_results m
                         WHERE m.job_id = j.id AND m.user_id = :userId
                     ), -1) DESC,
                     j.discovered_at DESC
            """, countQuery = """
            SELECT COUNT(*) FROM jobs j
            WHERE (j.imported_by_user_id IS NULL OR j.imported_by_user_id = :userId)
              AND (j.expires_at IS NULL OR j.expires_at > NOW())
              AND (:status = '' OR (j.status = :jobStatus AND NOT EXISTS (
                    SELECT 1 FROM job_match_results m
                    WHERE m.job_id = j.id AND m.user_id = :userId
              )) OR EXISTS (
                    SELECT 1 FROM job_match_results m
                    WHERE m.job_id = j.id AND m.user_id = :userId AND m.matching_status = :status
              ))
              AND (:q = ''
                   OR POSITION(LOWER(:q) IN LOWER(j.title)) > 0
                   OR POSITION(LOWER(:q) IN LOWER(j.company)) > 0
                   OR POSITION(LOWER(:q) IN LOWER(COALESCE(j.location, ''))) > 0
                   OR (LENGTH(:q) >= 3 AND (
                       LOWER(j.title) % LOWER(:q) OR LOWER(:q) <% LOWER(j.title)
                       OR LOWER(j.company) % LOWER(:q) OR LOWER(:q) <% LOWER(j.company)
                       OR LOWER(COALESCE(j.location, '')) % LOWER(:q)
                       OR LOWER(:q) <% LOWER(COALESCE(j.location, ''))
                   )))
            """, nativeQuery = true)
    Page<JobEntity> searchJobs(@Param("status") String status,
                               @Param("jobStatus") ApplicationStatus jobStatus,
                               @Param("q") String q,
                               @Param("indiaLocationBoost") boolean indiaLocationBoost,
                               @Param("userId") Long userId,
                               Pageable pageable);

    @Query(value = """
            SELECT candidate, category, MAX(score) AS score
            FROM (
                SELECT j.title AS candidate, 'title' AS category,
                       GREATEST(similarity(LOWER(j.title), LOWER(:q)),
                                word_similarity(LOWER(:q), LOWER(j.title))) AS score
                FROM jobs j
                WHERE (j.imported_by_user_id IS NULL OR j.imported_by_user_id = :userId)
                  AND (j.expires_at IS NULL OR j.expires_at > NOW())
                  AND (STARTS_WITH(LOWER(j.title), LOWER(:q))
                       OR LOWER(j.title) % LOWER(:q) OR LOWER(:q) <% LOWER(j.title))
                UNION ALL
                SELECT j.company AS candidate, 'company' AS category,
                       GREATEST(similarity(LOWER(j.company), LOWER(:q)),
                                word_similarity(LOWER(:q), LOWER(j.company))) AS score
                FROM jobs j
                WHERE (j.imported_by_user_id IS NULL OR j.imported_by_user_id = :userId)
                  AND (j.expires_at IS NULL OR j.expires_at > NOW())
                  AND (STARTS_WITH(LOWER(j.company), LOWER(:q))
                       OR LOWER(j.company) % LOWER(:q) OR LOWER(:q) <% LOWER(j.company))
                UNION ALL
                SELECT j.location AS candidate, 'location' AS category,
                       GREATEST(similarity(LOWER(j.location), LOWER(:q)),
                                word_similarity(LOWER(:q), LOWER(j.location))) AS score
                FROM jobs j
                WHERE (j.imported_by_user_id IS NULL OR j.imported_by_user_id = :userId)
                  AND (j.expires_at IS NULL OR j.expires_at > NOW())
                  AND j.location IS NOT NULL
                  AND (STARTS_WITH(LOWER(j.location), LOWER(:q))
                       OR LOWER(j.location) % LOWER(:q) OR LOWER(:q) <% LOWER(j.location))
            ) candidates
            GROUP BY candidate, category
            ORDER BY MAX(score) DESC, candidate
            LIMIT 8
            """, nativeQuery = true)
    List<Object[]> findSearchSuggestions(@Param("q") String query, @Param("userId") Long userId);
}
