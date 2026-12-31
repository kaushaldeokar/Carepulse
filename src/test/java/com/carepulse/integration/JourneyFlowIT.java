package com.carepulse.integration;

import static com.carepulse.channel.Channel.EMAIL;
import static com.carepulse.channel.Channel.SMS;
import static com.carepulse.preference.ConsentStatus.OPT_IN;
import static com.carepulse.preference.ConsentStatus.OPT_OUT;
import static org.assertj.core.api.Assertions.assertThat;

import com.carepulse.action.ActionService;
import com.carepulse.action.ActionType;
import com.carepulse.analytics.AnalyticsService;
import com.carepulse.campaign.CampaignService;
import com.carepulse.campaign.CampaignService.CampaignView;
import com.carepulse.campaign.CampaignService.StepSpec;
import com.carepulse.journey.JourneyScheduler;
import com.carepulse.outbox.OutboxPublisher;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class JourneyFlowIT extends AbstractIntegrationBase {

    @Autowired CampaignService campaigns;
    @Autowired OutboxPublisher outboxPublisher;
    @Autowired JourneyScheduler scheduler;
    @Autowired ActionService actions;
    @Autowired AnalyticsService analytics;

    private CampaignView scheduled(StepSpec... steps) {
        CampaignView c = campaigns.create("Reminder", "APPOINTMENT", List.of(steps));
        campaigns.schedule(c.id());
        return c;
    }

    @Test
    void scheduleCampaign_publishesOutbox_createsJourney_andWalksAllSteps() {
        patient("p1", "ada@example.com", Map.of(SMS, OPT_IN, EMAIL, OPT_IN));
        CampaignView c = scheduled(new StepSpec(SMS, "appointment_reminder_sms", 0),
                new StepSpec(EMAIL, "appointment_reminder_email", 3600));

        assertThat(count("SELECT count(*) FROM outbox_event WHERE published_at IS NULL")).isEqualTo(1);
        assertThat(string("SELECT status FROM campaign WHERE id = ?", c.id())).isEqualTo("SCHEDULED");

        outboxPublisher.publish();
        assertThat(count("SELECT count(*) FROM outbox_event WHERE published_at IS NULL")).isZero();
        assertThat(count("SELECT count(*) FROM journey_instance")).isEqualTo(1);
        assertThat(string("SELECT status FROM campaign WHERE id = ?", c.id())).isEqualTo("RUNNING");

        scheduler.tick();
        assertThat(count("SELECT count(*) FROM message")).isEqualTo(1);
        assertThat(string("SELECT channel FROM message")).isEqualTo("SMS");
        assertThat(string("SELECT status FROM message")).isEqualTo("DELIVERED");
        assertThat(string("SELECT state FROM journey_instance")).isEqualTo("WAITING");

        scheduler.tick(); // step 2 is not due for an hour
        assertThat(count("SELECT count(*) FROM message")).isEqualTo(1);

        makeDue();
        scheduler.tick();
        assertThat(count("SELECT count(*) FROM message")).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM delivery_event")).isEqualTo(4);
        assertThat(string("SELECT state FROM journey_instance")).isEqualTo("COMPLETED");
        assertThat(string("SELECT status FROM campaign WHERE id = ?", c.id())).isEqualTo("COMPLETED");
        assertThat(count("SELECT count(*) FROM audit_log WHERE action = 'CAMPAIGN_SCHEDULED'")).isEqualTo(1);
    }

    @Test
    void publishingTwice_doesNotDuplicateJourneys() {
        patient("p1", "ada@example.com", Map.of(SMS, OPT_IN));
        scheduled(new StepSpec(SMS, "appointment_reminder_sms", 0));
        outboxPublisher.publish();
        outboxPublisher.publish();
        assertThat(count("SELECT count(*) FROM journey_instance")).isEqualTo(1);
    }

    @Test
    void idempotencyKey_preventsDuplicateSend_whenAStepIsReprocessed() {
        patient("p1", "ada@example.com", Map.of(SMS, OPT_IN, EMAIL, OPT_IN));
        scheduled(new StepSpec(SMS, "appointment_reminder_sms", 0), new StepSpec(EMAIL, "appointment_reminder_email", 0));
        outboxPublisher.publish();
        scheduler.tick();
        assertThat(count("SELECT count(*) FROM message")).isEqualTo(1);

        // Simulate crash recovery: the journey is rewound to a step that was already sent.
        jdbc.update("UPDATE journey_instance SET current_step = 0, state = 'ACTIVE', "
                + "next_action_at = now() - interval '1 second'");
        scheduler.tick();

        assertThat(count("SELECT count(*) FROM message WHERE channel = 'SMS'")).isEqualTo(1);
        assertThat(string("SELECT state FROM journey_instance")).isEqualTo("WAITING");
    }

    @Test
    void patientAction_suppressesJourney_marksMessageActed_andCountsAsConversion() {
        patient("p1", "ada@example.com", Map.of(SMS, OPT_IN, EMAIL, OPT_IN));
        patient("p2", "bob@example.com", Map.of(SMS, OPT_IN, EMAIL, OPT_IN));
        CampaignView c = scheduled(new StepSpec(SMS, "appointment_reminder_sms", 0),
                new StepSpec(EMAIL, "appointment_reminder_email", 3600));
        outboxPublisher.publish();
        scheduler.tick();

        var result = actions.record("p1", ActionType.APPOINTMENT_CONFIRMED, "appt-1");
        assertThat(result.suppressedJourneys()).isEqualTo(1);

        makeDue();
        scheduler.tick();

        assertThat(string("SELECT state FROM journey_instance j JOIN patient p ON p.id = j.patient_id "
                + "WHERE p.patient_ref = 'p1'")).isEqualTo("SUPPRESSED");
        assertThat(count("SELECT count(*) FROM message m JOIN journey_instance j ON j.id = m.journey_instance_id "
                + "JOIN patient p ON p.id = j.patient_id WHERE p.patient_ref = 'p1'")).isEqualTo(1);
        assertThat(string("SELECT m.status FROM message m JOIN journey_instance j ON j.id = m.journey_instance_id "
                + "JOIN patient p ON p.id = j.patient_id WHERE p.patient_ref = 'p1'")).isEqualTo("ACTED");
        // p2 was not suppressed and continued to its second step
        assertThat(count("SELECT count(*) FROM message")).isEqualTo(3);

        var view = analytics.campaign(c.id());
        assertThat(view.totalJourneys()).isEqualTo(2);
        assertThat(view.convertedJourneys()).isEqualTo(1);
        assertThat(view.conversionRate()).isEqualTo(0.5);
        assertThat(view.journeysByState()).containsEntry("SUPPRESSED", 1L).containsEntry("COMPLETED", 1L);
    }

    @Test
    void dropOffs_listPatientsWithTwoOrMoreTouchesAndNoAction() {
        patient("quiet", "q@example.com", Map.of(SMS, OPT_IN));
        patient("acts", "a@example.com", Map.of(SMS, OPT_IN));
        scheduled(new StepSpec(SMS, "appointment_reminder_sms", 0), new StepSpec(SMS, "payment_due_sms", 0),
                new StepSpec(SMS, "appointment_reminder_sms", 0));
        outboxPublisher.publish();
        scheduler.tick();
        scheduler.tick();

        assertThat(analytics.dropOffs(2)).extracting("patientRef").containsExactlyInAnyOrder("quiet", "acts");

        actions.record("acts", ActionType.APPOINTMENT_CONFIRMED, "appt-9");
        var dropOffs = analytics.dropOffs(2);
        assertThat(dropOffs).extracting("patientRef").containsExactly("quiet");
        assertThat(dropOffs.get(0).touches()).isEqualTo(2);
        assertThat(analytics.dropOffs(3)).isEmpty();
    }

    @Test
    void consent_skipsOptedOutChannel_andExcludesPatientsWithNoOptIn() {
        patient("mixed", "m@example.com", Map.of(SMS, OPT_OUT, EMAIL, OPT_IN));
        patient("none", "n@example.com", Map.of(SMS, OPT_OUT, EMAIL, OPT_OUT));
        scheduled(new StepSpec(SMS, "appointment_reminder_sms", 0), new StepSpec(EMAIL, "appointment_reminder_email", 0));
        outboxPublisher.publish();

        assertThat(count("SELECT count(*) FROM journey_instance")).isEqualTo(1);
        scheduler.tick(); // SMS skipped
        assertThat(count("SELECT count(*) FROM message")).isZero();
        scheduler.tick(); // EMAIL sent
        assertThat(count("SELECT count(*) FROM message")).isEqualTo(1);
        assertThat(string("SELECT channel FROM message")).isEqualTo("EMAIL");
        assertThat(string("SELECT state FROM journey_instance")).isEqualTo("COMPLETED");
    }

    @Test
    void suppressionList_blocksAudienceAndInFlightJourneys() {
        patient("listed-early", "l@example.com", Map.of(SMS, OPT_IN));
        patient("listed-late", "k@example.com", Map.of(SMS, OPT_IN));
        patient("normal", "n@example.com", Map.of(SMS, OPT_IN));
        jdbc.update("INSERT INTO suppression_list (patient_id, reason) SELECT id, 'test' FROM patient "
                + "WHERE patient_ref = 'listed-early'");

        scheduled(new StepSpec(SMS, "appointment_reminder_sms", 0));
        outboxPublisher.publish();
        assertThat(count("SELECT count(*) FROM journey_instance")).isEqualTo(2);

        jdbc.update("INSERT INTO suppression_list (patient_id, reason, expires_at) SELECT id, 'test', now() + interval '1 day' "
                + "FROM patient WHERE patient_ref = 'listed-late'");
        scheduler.tick();

        assertThat(count("SELECT count(*) FROM message")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM journey_instance WHERE state = 'SUPPRESSED'")).isEqualTo(1);
    }

    @Test
    void unknownCampaignAndPatient_areReportedAsNotFound() {
        org.junit.jupiter.api.Assertions.assertThrows(com.carepulse.common.NotFoundException.class,
                () -> campaigns.get(UUID.randomUUID()));
        org.junit.jupiter.api.Assertions.assertThrows(com.carepulse.common.NotFoundException.class,
                () -> actions.record("ghost", ActionType.PAYMENT_POSTED, null));
    }
}
