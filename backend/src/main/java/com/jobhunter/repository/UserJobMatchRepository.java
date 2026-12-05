package com.jobhunter.repository;

import com.jobhunter.domain.UserJobMatchEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserJobMatchRepository extends JpaRepository<UserJobMatchEntity, Long> {
    Optional<UserJobMatchEntity> findByUserIdAndJobId(Long userId, Long jobId);
    List<UserJobMatchEntity> findByUserId(Long userId);
    long countByUserIdAndMatchScoreGreaterThanEqual(Long userId, int minimumScore);
}
