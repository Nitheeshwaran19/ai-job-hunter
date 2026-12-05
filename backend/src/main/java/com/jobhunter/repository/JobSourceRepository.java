package com.jobhunter.repository;
import com.jobhunter.domain.JobSourceEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface JobSourceRepository extends JpaRepository<JobSourceEntity, Long> {
    Optional<JobSourceEntity> findByCode(String code);
    List<JobSourceEntity> findByEnabledTrue();
}
