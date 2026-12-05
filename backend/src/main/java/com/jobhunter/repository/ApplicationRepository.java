package com.jobhunter.repository;
import com.jobhunter.domain.ApplicationEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ApplicationRepository extends JpaRepository<ApplicationEntity, Long> {
    Optional<ApplicationEntity> findByUserIdAndJobId(Long userId, Long jobId);
    Optional<ApplicationEntity> findByIdAndUserId(Long id, Long userId);
    List<ApplicationEntity> findByUserIdOrderByUpdatedAtDesc(Long userId);
}
