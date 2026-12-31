package com.carepulse.journey;

import com.carepulse.message.MessageDispatcher;
import com.carepulse.preference.Patient;
import com.carepulse.preference.PatientRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Advances one journey by at most one step, in its own transaction, holding a row lock. */
@Service
public class JourneyProcessor {

    private static final Logger log = LoggerFactory.getLogger(JourneyProcessor.class);

    private final JourneyInstanceRepository journeys;
    private final JourneyStepRepository stepsRepo;
    private final PatientRepository patients;
    private final PreSendCheckChain checks;
    private final MessageDispatcher dispatcher;
    private final JourneyStateMachine machine;
    private final JourneyLifecycle lifecycle;
    private final Clock clock;

    public JourneyProcessor(JourneyInstanceRepository journeys, JourneyStepRepository stepsRepo,
                            PatientRepository patients, PreSendCheckChain checks, MessageDispatcher dispatcher,
                            JourneyStateMachine machine, JourneyLifecycle lifecycle, Clock clock) {
        this.journeys = journeys;
        this.stepsRepo = stepsRepo;
        this.patients = patients;
        this.checks = checks;
        this.dispatcher = dispatcher;
        this.machine = machine;
        this.lifecycle = lifecycle;
        this.clock = clock;
    }

    @Transactional
    public void process(UUID journeyId) {
        Instant now = clock.instant();
        JourneyInstance journey = journeys.findForUpdate(journeyId).orElse(null);
        // Re-check under the lock: another replica or a patient action may have got here first.
        if (journey == null || !isLive(journey) || journey.getNextActionAt().isAfter(now)) {
            return;
        }
        if (journey.getState() == JourneyState.WAITING) {
            machine.apply(journey, JourneyState.ACTIVE);
        }

        List<JourneyStep> steps = stepsRepo.findByCampaignIdOrderByStepOrder(journey.getCampaignId());
        if (journey.getCurrentStep() >= steps.size()) {
            lifecycle.complete(journey);
            return;
        }
        JourneyStep step = steps.get(journey.getCurrentStep());
        Patient patient = patients.findById(journey.getPatientId()).orElseThrow();

        CheckResult result = checks.evaluate(new SendContext(journey, patient, step, now));
        switch (result.outcome()) {
            case SUPPRESS -> {
                log.info("Journey {} suppressed: {}", journey.getId(), result.reason());
                lifecycle.suppress(journey);
            }
            case DEFER -> {
                journey.setNextActionAt(result.deferUntil());
                machine.apply(journey, JourneyState.WAITING);
            }
            case SKIP_CHANNEL -> {
                log.info("Journey {} skipping step {}: {}", journey.getId(), step.getStepOrder(), result.reason());
                advance(journey, steps, now, true);
            }
            case PASS -> {
                dispatcher.dispatch(journey, patient, step, 1);
                advance(journey, steps, now, false);
            }
        }
    }

    /** A skipped step moves on immediately; after a real send the next step waits its configured delay. */
    private void advance(JourneyInstance journey, List<JourneyStep> steps, Instant now, boolean immediate) {
        int next = journey.getCurrentStep() + 1;
        journey.setCurrentStep(next);
        if (next >= steps.size()) {
            lifecycle.complete(journey);
        } else if (immediate) {
            journey.setNextActionAt(now);
        } else {
            journey.setNextActionAt(now.plusSeconds(steps.get(next).getWaitSeconds()));
            machine.apply(journey, JourneyState.WAITING);
        }
    }

    private static boolean isLive(JourneyInstance j) {
        return j.getState() == JourneyState.ACTIVE || j.getState() == JourneyState.WAITING;
    }
}
