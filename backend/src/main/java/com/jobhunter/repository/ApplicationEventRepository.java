package com.jobhunter.repository;
import com.jobhunter.domain.ApplicationEventEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ApplicationEventRepository extends JpaRepository<ApplicationEventEntity, Long> {
    List<ApplicationEventEntity> findByApplicationIdOrderByCreatedAtAsc(Long applicationId);
}
