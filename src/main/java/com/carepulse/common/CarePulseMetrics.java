package com.carepulse.common;

import com.carepulse.dlq.DeadLetterRepository;
import com.carepulse.journey.JourneyInstanceRepository;
import com.carepulse.journey.JourneyState;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Central place for CarePulse's Micrometer metrics (exported as carepulse_* on /actuator/prometheus). */
@Component
public class CarePulseMetrics {

    private static final Logger log = LoggerFactory.getLogger(CarePulseMetrics.class);

    private final MeterRegistry registry;
    private final Counter journeysCompleted;
    private final Counter journeysSuppressed;
    private final Timer schedulerRun;

    public CarePulseMetrics(MeterRegistry registry, JourneyInstanceRepository journeys, DeadLetterRepository deadLetters) {
        this.registry = registry;
        this.journeysCompleted = Counter.builder("carepulse.journeys.completed").register(registry);
        this.journeysSuppressed = Counter.builder("carepulse.journeys.suppressed").register(registry);
        this.schedulerRun = Timer.builder("carepulse.scheduler.run").register(registry);

        Gauge.builder("carepulse.dead_letter.depth", () -> safeCount(() -> deadLetters.countByReplayedAtIsNull()))
                .register(registry);
        for (JourneyState state : JourneyState.values()) {
            Gauge.builder("carepulse.journey.state", () -> safeCount(() -> journeys.countByState(state)))
                    .tag("state", state.name())
                    .register(registry);
        }
    }

    public void messageSent(String channel, String status) {
        registry.counter("carepulse.messages.sent", "channel", channel, "status", status).increment();
    }

    public void journeyCompleted() {
        journeysCompleted.increment();
    }

    public void journeySuppressed() {
        journeysSuppressed.increment();
    }

    public Timer schedulerRun() {
        return schedulerRun;
    }

    private double safeCount(java.util.function.LongSupplier supplier) {
        try {
            return supplier.getAsLong();
        } catch (RuntimeException e) {
            log.warn("Gauge query failed: {}", e.getMessage());
            return Double.NaN;
        }
    }
}
