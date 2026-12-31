package com.carepulse.dlq;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeadLetterRepository extends JpaRepository<DeadLetter, UUID> {

    long countByReplayedAtIsNull();

    java.util.List<DeadLetter> findTop50ByOrderByCreatedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DeadLetter d where d.id = :id")
    Optional<DeadLetter> findForUpdate(@Param("id") UUID id);
}
