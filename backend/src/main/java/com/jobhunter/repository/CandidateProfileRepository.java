package com.jobhunter.repository;
import com.jobhunter.domain.CandidateProfileEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface CandidateProfileRepository extends JpaRepository<CandidateProfileEntity, Long> {
    Optional<CandidateProfileEntity> findByUserId(Long userId);
}
