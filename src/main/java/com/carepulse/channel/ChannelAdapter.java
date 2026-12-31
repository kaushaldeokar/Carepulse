package com.carepulse.channel;

import com.carepulse.journey.JourneyStep;
import com.carepulse.message.DeliveryEventType;
import com.carepulse.preference.Patient;
import java.util.Map;
import java.util.Optional;

/** Strategy: one implementation per channel. */
public interface ChannelAdapter {

    Channel channel();

    /** Never throws for provider failures; returns a failed result once retries are exhausted. */
    SendResult send(Patient patient, JourneyStep step);

    /** Translates a provider webhook payload into a delivery event (hook for a future callback endpoint). */
    Optional<DeliveryEventType> parseCallback(Map<String, String> payload);
}
