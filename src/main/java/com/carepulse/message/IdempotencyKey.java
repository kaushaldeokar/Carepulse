package com.carepulse.message;

import java.util.UUID;

public final class IdempotencyKey {

    private IdempotencyKey() {
    }

    /** campaignId:patientRef:stepId:attempt */
    public static String of(UUID campaignId, String patientRef, UUID stepId, int attempt) {
        return campaignId + ":" + patientRef + ":" + stepId + ":" + attempt;
    }
}
