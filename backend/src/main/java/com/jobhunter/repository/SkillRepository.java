package com.jobhunter.repository;
import com.jobhunter.domain.SkillEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface SkillRepository extends JpaRepository<SkillEntity, Long> {
    Optional<SkillEntity> findByNameIgnoreCase(String name);
}
