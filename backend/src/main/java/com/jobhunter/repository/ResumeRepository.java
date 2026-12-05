package com.jobhunter.repository;
import com.jobhunter.domain.ResumeEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ResumeRepository extends JpaRepository<ResumeEntity, Long> {
    Optional<ResumeEntity> findFirstByUserIdAndMasterTrueOrderByCreatedAtDesc(Long userId);
}
