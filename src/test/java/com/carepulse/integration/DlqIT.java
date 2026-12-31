package com.carepulse.integration;

import static com.carepulse.channel.Channel.EMAIL;
import static com.carepulse.preference.ConsentStatus.OPT_IN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carepulse.campaign.CampaignService;
import com.carepulse.campaign.CampaignService.StepSpec;
import com.carepulse.common.ConflictException;
import com.carepulse.common.PiiEncryptor;
import com.carepulse.dlq.DlqService;
import com.carepulse.journey.JourneyScheduler;
import com.carepulse.message.MessageStatus;
import com.carepulse.outbox.OutboxPublisher;
import com.carepulse.preference.PatientRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

// Longer backoff than the shared config so the retry schedule (100ms, then 200ms) is observable.
@TestPropertySource(properties = "carepulse.provider.retry-delay-ms=100")
class DlqIT extends AbstractIntegrationBase {

    @Autowired CampaignService campaigns;
    @Autowired OutboxPublisher outboxPublisher;
    @Autowired JourneyScheduler scheduler;
    @Autowired DlqService dlq;
    @Autowired PatientRepository patients;
    @Autowired PiiEncryptor encryptor;

    @Test
    void providerFailure_retriesThenDeadLetters_andReplayRecovers() {
        patient("flaky", "fail@example.com", Map.of(EMAIL, OPT_IN));
        var c = campaigns.create("Pay", "PAYMENT", List.of(new StepSpec(EMAIL, "payment_due_email", 0)));
        campaigns.schedule(c.id());
        outboxPublisher.publish();

        long started = System.nanoTime();
        scheduler.tick();
        long elapsedMs = (System.nanoTime() - started) / 1_000_000;

        // 3 attempts => two backoff waits (100ms + 200ms)
        assertThat(elapsedMs).isGreaterThanOrEqualTo(290);
        assertThat(string("SELECT status FROM message")).isEqualTo("DEAD_LETTERED");
        assertThat(count("SELECT count(*) FROM dead_letter WHERE replayed_at IS NULL")).isEqualTo(1);
        assertThat(string("SELECT state FROM journey_instance")).isEqualTo("COMPLETED");

        // The patient fixes their address; staff replays.
        var patient = patients.findByPatientRef("flaky").orElseThrow();
        patient.setEmailEnc(encryptor.encrypt("ok@example.com"));
        patients.save(patient);

        UUID deadLetterId = jdbc.queryForObject("SELECT id FROM dead_letter", UUID.class);
        var result = dlq.replay(deadLetterId);

        assertThat(result.attempt()).isEqualTo(2);
        assertThat(result.status()).isEqualTo(MessageStatus.DELIVERED);
        assertThat(count("SELECT count(*) FROM message")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM dead_letter WHERE replayed_at IS NOT NULL")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'DLQ_REPLAYED'")).isEqualTo(1);

        assertThatThrownBy(() -> dlq.replay(deadLetterId)).isInstanceOf(ConflictException.class);
    }

    @Test
    void replayThatFailsAgain_createsANewDeadLetter() {
        patient("hopeless", "fail@example.com", Map.of(EMAIL, OPT_IN));
        var c = campaigns.create("Pay", "PAYMENT", List.of(new StepSpec(EMAIL, "payment_due_email", 0)));
        campaigns.schedule(c.id());
        outboxPublisher.publish();
        scheduler.tick();

        var result = dlq.replay(jdbc.queryForObject("SELECT id FROM dead_letter", UUID.class));

        assertThat(result.status()).isEqualTo(MessageStatus.DEAD_LETTERED);
        assertThat(count("SELECT count(*) FROM dead_letter")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM dead_letter WHERE replayed_at IS NULL")).isEqualTo(1);
    }
}
