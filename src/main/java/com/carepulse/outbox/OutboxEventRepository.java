package com.carepulse.outbox;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    @Query("select e.id from OutboxEvent e where e.publishedAt is null order by e.createdAt")
    List<UUID> findUnpublishedIds(Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from OutboxEvent e where e.id = :id and e.publishedAt is null")
    Optional<OutboxEvent> lockUnpublished(@Param("id") UUID id);

    long countByPublishedAtIsNull();
}
