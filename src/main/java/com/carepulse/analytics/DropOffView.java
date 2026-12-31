package com.carepulse.analytics;

import java.time.Instant;
import java.util.UUID;

public record DropOffView(String patientRef, UUID campaignId, long touches, Instant firstTouchAt,
                          Instant lastTouchAt) {
}
