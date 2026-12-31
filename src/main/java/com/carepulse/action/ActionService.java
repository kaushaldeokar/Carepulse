package com.carepulse.action;

import com.carepulse.audit.AuditService;
import com.carepulse.common.NotFoundException;
import com.carepulse.journey.JourneyInstance;
import com.carepulse.journey.JourneyInstanceRepository;
import com.carepulse.journey.JourneyLifecycle;
import com.carepulse.journey.JourneyState;
import com.carepulse.message.Message;
import com.carepulse.message.MessageRepository;
import com.carepulse.message.MessageStatus;
import com.carepulse.preference.Patient;
import com.carepulse.preference.PatientRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActionService {

    public record ActionResult(UUID actionId, int suppressedJourneys) {
    }

    private static final List<MessageStatus> ATTRIBUTABLE =
            List.of(MessageStatus.SENT, MessageStatus.DELIVERED, MessageStatus.READ);

    private final PatientRepository patients;
    private final PatientActionRepository actions;
    private final JourneyInstanceRepository journeys;
    private final MessageRepository messages;
    private final JourneyLifecycle lifecycle;
    private final AuditService audit;

    public ActionService(PatientRepository patients, PatientActionRepository actions,
                         JourneyInstanceRepository journeys, MessageRepository messages,
                         JourneyLifecycle lifecycle, AuditService audit) {
        this.patients = patients;
        this.actions = actions;
        this.journeys = journeys;
        this.messages = messages;
        this.lifecycle = lifecycle;
        this.audit = audit;
    }

    /**
     * Records the action, attributes it to the patient's most recent delivered message per journey (for
     * conversion analytics) and suppresses every journey still in flight so no further steps are sent.
     */
    @Transactional
    public ActionResult record(String patientRef, ActionType type, String referenceId) {
        Patient patient = patients.findByPatientRef(patientRef)
                .orElseThrow(() -> new NotFoundException("Unknown patient: " + patientRef));
        PatientAction action = actions.save(new PatientAction(patient.getId(), type, referenceId));

        int suppressed = 0;
        // IDs only, then lock each row: avoids acting on a stale entity the scheduler changed meanwhile.
        for (UUID journeyId : journeys.findIdsByPatientId(patient.getId())) {
            JourneyInstance journey = journeys.findForUpdate(journeyId).orElseThrow();
            if (journey.getState() == JourneyState.SUPPRESSED) {
                continue;
            }
            attribute(journey);
            if (journey.getState() == JourneyState.ACTIVE || journey.getState() == JourneyState.WAITING) {
                lifecycle.suppress(journey);
                suppressed++;
            }
        }
        audit.record("PATIENT_ACTION_RECORDED", "patient", patientRef);
        return new ActionResult(action.getId(), suppressed);
    }

    private void attribute(JourneyInstance journey) {
        if (messages.existsByJourneyInstanceIdAndStatus(journey.getId(), MessageStatus.ACTED)) {
            return;
        }
        messages.findFirstByJourneyInstanceIdAndStatusInOrderByCreatedAtDesc(journey.getId(), ATTRIBUTABLE)
                .ifPresent((Message m) -> m.setStatus(MessageStatus.ACTED));
    }
}
