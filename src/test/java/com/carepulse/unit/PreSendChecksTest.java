package com.carepulse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.carepulse.channel.Channel;
import com.carepulse.journey.CheckResult;
import com.carepulse.journey.CheckResult.Outcome;
import com.carepulse.journey.ConsentCheck;
import com.carepulse.journey.JourneyInstance;
import com.carepulse.journey.JourneyStep;
import com.carepulse.journey.PreSendCheck;
import com.carepulse.journey.PreSendCheckChain;
import com.carepulse.journey.QuietHoursCheck;
import com.carepulse.journey.SendContext;
import com.carepulse.journey.SuppressionCheck;
import com.carepulse.preference.ConsentStatus;
import com.carepulse.preference.Patient;
import com.carepulse.preference.PatientConsent;
import com.carepulse.preference.PatientConsentRepository;
import com.carepulse.suppression.SuppressionListRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PreSendChecksTest {

    private static final Instant NOW = Instant.parse("2026-01-01T17:00:00Z"); // 22:30 in Asia/Kolkata

    private static SendContext ctx(Channel channel, String timezone, Instant now) {
        Patient patient = new Patient();
        patient.setId(UUID.randomUUID());
        patient.setPatientRef("p1");
        patient.setTimezone(timezone);
        JourneyStep step = new JourneyStep(UUID.randomUUID(), 0, channel, "t", 0);
        return new SendContext(new JourneyInstance(step.getCampaignId(), patient.getId(), now), patient, step, now);
    }

    @Test
    void consentCheck_passesOnlyWithExplicitOptIn() {
        PatientConsentRepository repo = mock(PatientConsentRepository.class);
        SendContext ctx = ctx(Channel.SMS, "UTC", NOW);
        ConsentCheck check = new ConsentCheck(repo);

        when(repo.findByPatientIdAndChannel(ctx.patient().getId(), Channel.SMS)).thenReturn(
                Optional.of(new PatientConsent(ctx.patient().getId(), Channel.SMS, ConsentStatus.OPT_IN)));
        assertThat(check.check(ctx).outcome()).isEqualTo(Outcome.PASS);

        when(repo.findByPatientIdAndChannel(ctx.patient().getId(), Channel.SMS)).thenReturn(
                Optional.of(new PatientConsent(ctx.patient().getId(), Channel.SMS, ConsentStatus.OPT_OUT)));
        assertThat(check.check(ctx).outcome()).isEqualTo(Outcome.SKIP_CHANNEL);

        when(repo.findByPatientIdAndChannel(ctx.patient().getId(), Channel.SMS)).thenReturn(Optional.empty());
        assertThat(check.check(ctx).outcome()).isEqualTo(Outcome.SKIP_CHANNEL);
    }

    @Test
    void suppressionCheck_suppressesListedPatients() {
        SuppressionListRepository repo = mock(SuppressionListRepository.class);
        SendContext ctx = ctx(Channel.SMS, "UTC", NOW);
        SuppressionCheck check = new SuppressionCheck(repo);

        when(repo.isSuppressed(ctx.patient().getId(), NOW)).thenReturn(true);
        assertThat(check.check(ctx).outcome()).isEqualTo(Outcome.SUPPRESS);

        when(repo.isSuppressed(ctx.patient().getId(), NOW)).thenReturn(false);
        assertThat(check.check(ctx).outcome()).isEqualTo(Outcome.PASS);
    }

    @Test
    void quietHours_defersUntilLocalMorning() {
        QuietHoursCheck check = new QuietHoursCheck(true, "21:00", "08:00");

        // 22:30 local, before midnight -> resume 08:00 local the next day (02:30Z)
        CheckResult late = check.check(ctx(Channel.SMS, "Asia/Kolkata", NOW));
        assertThat(late.outcome()).isEqualTo(Outcome.DEFER);
        assertThat(late.deferUntil()).isEqualTo(Instant.parse("2026-01-02T02:30:00Z"));

        // 01:30 local, after midnight -> resume 08:00 local the same day (02:30Z)
        CheckResult early = check.check(ctx(Channel.PUSH, "Asia/Kolkata", Instant.parse("2026-01-01T20:00:00Z")));
        assertThat(early.outcome()).isEqualTo(Outcome.DEFER);
        assertThat(early.deferUntil()).isEqualTo(Instant.parse("2026-01-02T02:30:00Z"));
    }

    @Test
    void quietHours_passesDuringTheDay_forEmail_andWhenDisabled() {
        QuietHoursCheck check = new QuietHoursCheck(true, "21:00", "08:00");
        assertThat(check.check(ctx(Channel.SMS, "Asia/Kolkata", Instant.parse("2026-01-01T06:00:00Z"))).passed())
                .isTrue();
        assertThat(check.check(ctx(Channel.EMAIL, "Asia/Kolkata", NOW)).passed()).isTrue();
        assertThat(new QuietHoursCheck(false, "21:00", "08:00").check(ctx(Channel.SMS, "Asia/Kolkata", NOW)).passed())
                .isTrue();
    }

    @Test
    void quietHours_fallsBackToUtcForUnknownTimezone() {
        QuietHoursCheck check = new QuietHoursCheck(true, "21:00", "08:00");
        assertThat(check.check(ctx(Channel.SMS, "Not/AZone", Instant.parse("2026-01-01T12:00:00Z"))).passed())
                .isTrue();
    }

    @Test
    void chain_shortCircuitsOnFirstFailure() {
        PreSendCheck pass = c -> CheckResult.pass();
        PreSendCheck skip = c -> CheckResult.skipChannel("no consent");
        PreSendCheck never = mock(PreSendCheck.class);

        PreSendCheckChain chain = new PreSendCheckChain(List.of(pass, skip, never));
        assertThat(chain.evaluate(ctx(Channel.SMS, "UTC", NOW)).outcome()).isEqualTo(Outcome.SKIP_CHANNEL);
        verifyNoInteractions(never);

        assertThat(new PreSendCheckChain(List.of(pass, pass)).evaluate(ctx(Channel.SMS, "UTC", NOW)).passed()).isTrue();
    }
}
