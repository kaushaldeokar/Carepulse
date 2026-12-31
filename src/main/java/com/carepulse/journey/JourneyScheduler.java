package com.carepulse.journey;

import com.carepulse.common.CarePulseMetrics;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Observer: polls for journeys whose next_action_at has passed and advances each one. */
@Component
public class JourneyScheduler {

    private static final Logger log = LoggerFactory.getLogger(JourneyScheduler.class);
    private static final List<JourneyState> LIVE = List.of(JourneyState.ACTIVE, JourneyState.WAITING);

    private final JourneyInstanceRepository journeys;
    private final JourneyProcessor processor;
    private final CarePulseMetrics metrics;
    private final Clock clock;
    private final int batchSize;

    public JourneyScheduler(JourneyInstanceRepository journeys, JourneyProcessor processor,
                            CarePulseMetrics metrics, Clock clock,
                            @Value("${carepulse.scheduler.batch-size:100}") int batchSize) {
        this.journeys = journeys;
        this.processor = processor;
        this.metrics = metrics;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${carepulse.scheduler.journey-interval-ms:5000}")
    public void tick() {
        metrics.schedulerRun().record(() -> {
            List<UUID> due = journeys.findDueIds(LIVE, clock.instant(), PageRequest.of(0, batchSize));
            for (UUID id : due) {
                try {
                    processor.process(id);
                } catch (RuntimeException e) {
                    log.error("Failed to process journey {}", id, e);
                }
            }
        });
    }
}
