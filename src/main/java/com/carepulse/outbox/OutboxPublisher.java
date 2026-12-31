package com.carepulse.outbox;

import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Polls unpublished outbox rows. A failing event stays unpublished and is retried on the next poll. */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outbox;
    private final OutboxEventProcessor processor;
    private final int batchSize;

    public OutboxPublisher(OutboxEventRepository outbox, OutboxEventProcessor processor,
                           @Value("${carepulse.outbox.batch-size:50}") int batchSize) {
        this.outbox = outbox;
        this.processor = processor;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${carepulse.outbox.interval-ms:1000}")
    public void publish() {
        List<UUID> ids = outbox.findUnpublishedIds(PageRequest.of(0, batchSize));
        for (UUID id : ids) {
            try {
                processor.process(id);
            } catch (RuntimeException e) {
                log.error("Outbox event {} failed; will retry", id, e);
            }
        }
    }
}
