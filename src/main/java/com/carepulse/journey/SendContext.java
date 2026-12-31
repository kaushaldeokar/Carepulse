package com.carepulse.journey;

import com.carepulse.preference.Patient;
import java.time.Instant;

public record SendContext(JourneyInstance journey, Patient patient, JourneyStep step, Instant now) {
}
