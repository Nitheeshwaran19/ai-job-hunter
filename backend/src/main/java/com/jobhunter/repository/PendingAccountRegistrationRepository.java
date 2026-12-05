package com.jobhunter.repository;

import com.jobhunter.domain.PendingAccountRegistrationEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

public interface PendingAccountRegistrationRepository
        extends JpaRepository<PendingAccountRegistrationEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pending FROM PendingAccountRegistrationEntity pending WHERE pending.email = :email")
    Optional<PendingAccountRegistrationEntity> findByEmailForUpdate(@Param("email") String email);
}
