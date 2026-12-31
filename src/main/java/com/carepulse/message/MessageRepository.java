package com.carepulse.message;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    Optional<Message> findByIdempotencyKey(String idempotencyKey);

    List<Message> findByJourneyInstanceIdOrderByCreatedAt(UUID journeyInstanceId);

    List<Message> findByJourneyInstanceIdInOrderByCreatedAt(Collection<UUID> journeyInstanceIds);

    Optional<Message> findFirstByJourneyInstanceIdAndStatusInOrderByCreatedAtDesc(
            UUID journeyInstanceId, Collection<MessageStatus> statuses);

    boolean existsByJourneyInstanceIdAndStatus(UUID journeyInstanceId, MessageStatus status);
}
