package com.carepulse.dlq;

import com.carepulse.audit.AuditService;
import com.carepulse.common.ConflictException;
import com.carepulse.common.NotFoundException;
import com.carepulse.journey.JourneyInstance;
import com.carepulse.journey.JourneyInstanceRepository;
import com.carepulse.journey.JourneyStep;
import com.carepulse.journey.JourneyStepRepository;
import com.carepulse.message.Message;
import com.carepulse.message.MessageDispatcher;
import com.carepulse.message.MessageRepository;
import com.carepulse.message.MessageStatus;
import com.carepulse.preference.Patient;
import com.carepulse.preference.PatientRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DlqService {

    public record ReplayResult(UUID deadLetterId, UUID newMessageId, int attempt, MessageStatus status) {
    }

    private final DeadLetterRepository deadLetters;
    private final MessageRepository messages;
    private final JourneyInstanceRepository journeys;
    private final JourneyStepRepository steps;
    private final PatientRepository patients;
    private final MessageDispatcher dispatcher;
    private final AuditService audit;
    private final Clock clock;

    public DlqService(DeadLetterRepository deadLetters, MessageRepository messages,
                      JourneyInstanceRepository journeys, JourneyStepRepository steps, PatientRepository patients,
                      MessageDispatcher dispatcher, AuditService audit, Clock clock) {
        this.deadLetters = deadLetters;
        this.messages = messages;
        this.journeys = journeys;
        this.steps = steps;
        this.patients = patients;
        this.dispatcher = dispatcher;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Re-sends with attempt+1 (a fresh idempotency key). Consent and quiet-hours checks are deliberately not
     * re-run: replay is an explicit staff decision. If the replay fails too, it lands in the DLQ as a new entry.
     */
    @Transactional
    public ReplayResult replay(UUID deadLetterId) {
        DeadLetter dl = deadLetters.findForUpdate(deadLetterId)
                .orElseThrow(() -> new NotFoundException("Unknown dead letter: " + deadLetterId));
        if (dl.getReplayedAt() != null) {
            throw new ConflictException("Dead letter already replayed");
        }
        Message original = messages.findById(dl.getMessageId()).orElseThrow();
        JourneyInstance journey = journeys.findById(original.getJourneyInstanceId()).orElseThrow();
        JourneyStep step = steps.findById(original.getStepId()).orElseThrow();
        Patient patient = patients.findById(journey.getPatientId()).orElseThrow();

        Message replayed = dispatcher.dispatch(journey, patient, step, original.getAttempt() + 1);
        dl.setReplayedAt(clock.instant());
        audit.record("DLQ_REPLAYED", "dead_letter", deadLetterId.toString());
        return new ReplayResult(deadLetterId, replayed.getId(), replayed.getAttempt(), replayed.getStatus());
    }
}
