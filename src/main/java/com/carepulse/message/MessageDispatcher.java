package com.carepulse.message;

import com.carepulse.channel.ChannelAdapterFactory;
import com.carepulse.channel.SendResult;
import com.carepulse.common.CarePulseMetrics;
import com.carepulse.dlq.DeadLetter;
import com.carepulse.dlq.DeadLetterRepository;
import com.carepulse.journey.JourneyInstance;
import com.carepulse.journey.JourneyStep;
import com.carepulse.preference.Patient;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Single path for sending a message: idempotency check -> message row -> channel adapter (with retries)
 * -> delivery events, or dead letter once retries are exhausted.
 */
@Service
public class MessageDispatcher {

    private static final Logger log = LoggerFactory.getLogger(MessageDispatcher.class);

    private final MessageRepository messages;
    private final DeliveryEventRepository events;
    private final DeadLetterRepository deadLetters;
    private final ChannelAdapterFactory adapters;
    private final CarePulseMetrics metrics;

    public MessageDispatcher(MessageRepository messages, DeliveryEventRepository events,
                             DeadLetterRepository deadLetters, ChannelAdapterFactory adapters,
                             CarePulseMetrics metrics) {
        this.messages = messages;
        this.events = events;
        this.deadLetters = deadLetters;
        this.adapters = adapters;
        this.metrics = metrics;
    }

    /** Returns the existing message untouched if this (campaign, patient, step, attempt) was already sent. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Message dispatch(JourneyInstance journey, Patient patient, JourneyStep step, int attempt) {
        String key = IdempotencyKey.of(journey.getCampaignId(), patient.getPatientRef(), step.getId(), attempt);
        Optional<Message> existing = messages.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            log.info("Skipping duplicate send for key {}", key);
            return existing.get();
        }

        Message message = messages.save(new Message(journey.getId(), step.getId(), step.getChannel(), key, attempt));
        SendResult result = adapters.forChannel(step.getChannel()).send(patient, step);
        String channel = step.getChannel().name();

        if (result.success()) {
            message.setStatus(MessageStatus.DELIVERED);
            events.save(new DeliveryEvent(message.getId(), DeliveryEventType.SENT));
            events.save(new DeliveryEvent(message.getId(), DeliveryEventType.DELIVERED));
            metrics.messageSent(channel, "SENT");
        } else {
            message.setStatus(MessageStatus.DEAD_LETTERED);
            events.save(new DeliveryEvent(message.getId(), DeliveryEventType.FAILED));
            deadLetters.save(new DeadLetter(message.getId(), result.error(), Map.of(
                    "channel", channel,
                    "stepId", step.getId().toString(),
                    "journeyInstanceId", journey.getId().toString(),
                    "attempt", attempt)));
            metrics.messageSent(channel, "FAILED");
            log.warn("Message {} dead-lettered: {}", message.getId(), result.error());
        }
        return message;
    }
}
