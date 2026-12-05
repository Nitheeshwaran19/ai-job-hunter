package com.jobhunter.repository;
import com.jobhunter.domain.SearchPreferenceEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface SearchPreferenceRepository extends JpaRepository<SearchPreferenceEntity, Long> {
    Optional<SearchPreferenceEntity> findByUserId(Long userId);
}
