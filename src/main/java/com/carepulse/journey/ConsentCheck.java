package com.carepulse.journey;

import com.carepulse.preference.ConsentStatus;
import com.carepulse.preference.PatientConsentRepository;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** No explicit OPT_IN for the step's channel means no send; the journey moves on to the next step. */
@Component
@Order(1)
public class ConsentCheck implements PreSendCheck {

    private final PatientConsentRepository consents;

    public ConsentCheck(PatientConsentRepository consents) {
        this.consents = consents;
    }

    @Override
    public CheckResult check(SendContext ctx) {
        boolean optedIn = consents.findByPatientIdAndChannel(ctx.patient().getId(), ctx.step().getChannel())
                .map(c -> c.getStatus() == ConsentStatus.OPT_IN)
                .orElse(false);
        return optedIn ? CheckResult.pass() : CheckResult.skipChannel("No opt-in for " + ctx.step().getChannel());
    }
}
