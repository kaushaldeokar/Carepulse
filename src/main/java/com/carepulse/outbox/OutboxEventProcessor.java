package com.carepulse.outbox;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Handles one outbox event atomically: side effects and published_at commit (or roll back) together. */
@Service
public class OutboxEventProcessor {

    private static final Logger log = LoggerFactory.getLogger(OutboxEventProcessor.class);

    private final OutboxEventRepository outbox;
    private final AudienceService audience;
    private final Clock clock;

    public OutboxEventProcessor(OutboxEventRepository outbox, AudienceService audience, Clock clock) {
        this.outbox = outbox;
        this.audience = audience;
        this.clock = clock;
    }

    @Transactional
    public void process(UUID eventId) {
        outbox.lockUnpublished(eventId).ifPresent(event -> {
            switch (event.getEventType()) {
                case OutboxEvent.CAMPAIGN_SCHEDULED ->
                        audience.resolve(UUID.fromString(event.getPayloadJson().get("campaignId").toString()));
                default -> log.warn("Ignoring unknown outbox event type {}", event.getEventType());
            }
            event.setPublishedAt(clock.instant());
        });
    }
}
