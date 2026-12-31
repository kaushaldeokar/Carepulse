package com.carepulse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.carepulse.audit.AuditService;
import com.carepulse.campaign.Campaign;
import com.carepulse.campaign.CampaignRepository;
import com.carepulse.campaign.CampaignService;
import com.carepulse.campaign.CampaignService.StepSpec;
import com.carepulse.campaign.CampaignStatus;
import com.carepulse.channel.Channel;
import com.carepulse.channel.TemplateRenderer;
import com.carepulse.common.ConflictException;
import com.carepulse.journey.JourneyStepRepository;
import com.carepulse.outbox.OutboxEvent;
import com.carepulse.outbox.OutboxEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock CampaignRepository campaigns;
    @Mock JourneyStepRepository steps;
    @Mock OutboxEventRepository outbox;
    @Mock AuditService audit;
    @Mock TemplateRenderer templates;

    private final Instant now = Instant.parse("2026-01-01T10:00:00Z");
    private CampaignService service;
    private final UUID id = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CampaignService(campaigns, steps, outbox, audit, templates, Clock.fixed(now, ZoneOffset.UTC));
    }

    private Campaign campaign(CampaignStatus status) {
        Campaign c = new Campaign();
        c.setId(id);
        c.setStatus(status);
        return c;
    }

    @Test
    void schedule_marksCampaignScheduled_andWritesOutboxAndAudit() {
        Campaign c = campaign(CampaignStatus.DRAFT);
        when(campaigns.findForUpdate(id)).thenReturn(Optional.of(c));
        when(steps.findByCampaignIdOrderByStepOrder(id)).thenReturn(List.of());

        service.schedule(id);

        assertThat(c.getStatus()).isEqualTo(CampaignStatus.SCHEDULED);
        assertThat(c.getScheduledAt()).isEqualTo(now);
        ArgumentCaptor<OutboxEvent> event = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outbox).save(event.capture());
        assertThat(event.getValue().getEventType()).isEqualTo(OutboxEvent.CAMPAIGN_SCHEDULED);
        assertThat(event.getValue().getPayloadJson()).containsEntry("campaignId", id.toString());
        verify(audit).record("CAMPAIGN_SCHEDULED", "campaign", id.toString());
    }

    @Test
    void schedule_rejectsCampaignsThatAreNotDraft() {
        when(campaigns.findForUpdate(id)).thenReturn(Optional.of(campaign(CampaignStatus.RUNNING)));
        assertThatThrownBy(() -> service.schedule(id)).isInstanceOf(ConflictException.class);
    }

    @Test
    void create_rejectsUnknownTemplatesAndEmptySteps() {
        when(templates.exists("nope")).thenReturn(false);
        assertThatThrownBy(() -> service.create("n", "t", List.of(new StepSpec(Channel.SMS, "nope", 0))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nope");
        assertThatThrownBy(() -> service.create("n", "t", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        verify(campaigns, org.mockito.Mockito.never()).save(any());
    }
}
