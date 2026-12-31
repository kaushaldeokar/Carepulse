package com.carepulse.campaign;

import com.carepulse.audit.AuditService;
import com.carepulse.channel.Channel;
import com.carepulse.channel.TemplateRenderer;
import com.carepulse.common.ConflictException;
import com.carepulse.common.NotFoundException;
import com.carepulse.journey.JourneyStep;
import com.carepulse.journey.JourneyStepRepository;
import com.carepulse.outbox.OutboxEvent;
import com.carepulse.outbox.OutboxEventRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Facade: validation, persistence, outbox write and audit happen in one transaction per operation. */
@Service
public class CampaignService {

    public record StepSpec(Channel channel, String templateId, int waitSeconds) {
    }

    public record StepView(int order, Channel channel, String templateId, int waitSeconds) {
    }

    public record CampaignView(UUID id, String name, String type, CampaignStatus status, String createdBy,
                               java.time.Instant scheduledAt, List<StepView> steps) {
    }

    private final CampaignRepository campaigns;
    private final JourneyStepRepository steps;
    private final OutboxEventRepository outbox;
    private final AuditService audit;
    private final TemplateRenderer templates;
    private final Clock clock;

    public CampaignService(CampaignRepository campaigns, JourneyStepRepository steps, OutboxEventRepository outbox,
                           AuditService audit, TemplateRenderer templates, Clock clock) {
        this.campaigns = campaigns;
        this.steps = steps;
        this.outbox = outbox;
        this.audit = audit;
        this.templates = templates;
        this.clock = clock;
    }

    @Transactional
    public CampaignView create(String name, String type, List<StepSpec> specs) {
        if (specs == null || specs.isEmpty()) {
            throw new IllegalArgumentException("A campaign needs at least one step");
        }
        for (StepSpec s : specs) {
            if (s.waitSeconds() < 0) {
                throw new IllegalArgumentException("waitSeconds must not be negative");
            }
            if (!templates.exists(s.templateId())) {
                throw new IllegalArgumentException("Unknown template: " + s.templateId());
            }
        }
        Campaign campaign = new Campaign();
        campaign.setName(name);
        campaign.setType(type);
        campaign.setCreatedBy(actor());
        campaigns.save(campaign);
        for (int i = 0; i < specs.size(); i++) {
            StepSpec s = specs.get(i);
            steps.save(new JourneyStep(campaign.getId(), i, s.channel(), s.templateId(), s.waitSeconds()));
        }
        audit.record("CAMPAIGN_CREATED", "campaign", campaign.getId().toString());
        return view(campaign);
    }

    @Transactional(readOnly = true)
    public CampaignView get(UUID id) {
        return view(campaigns.findById(id).orElseThrow(() -> notFound(id)));
    }

    @Transactional(readOnly = true)
    public List<CampaignView> list() {
        return campaigns.findTop50ByOrderByCreatedAtDesc().stream().map(this::view).toList();
    }

    /** Status change and outbox row commit together, so a scheduled campaign can never lose its event. */
    @Transactional
    public CampaignView schedule(UUID id) {
        Campaign campaign = campaigns.findForUpdate(id).orElseThrow(() -> notFound(id));
        if (campaign.getStatus() != CampaignStatus.DRAFT) {
            throw new ConflictException("Campaign is " + campaign.getStatus() + ", only DRAFT can be scheduled");
        }
        campaign.setStatus(CampaignStatus.SCHEDULED);
        campaign.setScheduledAt(clock.instant());
        outbox.save(new OutboxEvent(OutboxEvent.CAMPAIGN_SCHEDULED, id.toString(), Map.of("campaignId", id.toString())));
        audit.record("CAMPAIGN_SCHEDULED", "campaign", id.toString());
        return view(campaign);
    }

    private CampaignView view(Campaign c) {
        List<StepView> stepViews = steps.findByCampaignIdOrderByStepOrder(c.getId()).stream()
                .map(s -> new StepView(s.getStepOrder(), s.getChannel(), s.getTemplateId(), s.getWaitSeconds()))
                .toList();
        return new CampaignView(c.getId(), c.getName(), c.getType(), c.getStatus(), c.getCreatedBy(),
                c.getScheduledAt(), stepViews);
    }

    private static NotFoundException notFound(UUID id) {
        return new NotFoundException("Unknown campaign: " + id);
    }

    private static String actor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : "system";
    }
}
