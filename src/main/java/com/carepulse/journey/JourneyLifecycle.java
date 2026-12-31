package com.carepulse.journey;

import com.carepulse.campaign.Campaign;
import com.carepulse.campaign.CampaignRepository;
import com.carepulse.campaign.CampaignStatus;
import com.carepulse.common.CarePulseMetrics;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Terminal transitions shared by the scheduler and patient-action handling. */
@Service
public class JourneyLifecycle {

    private static final List<JourneyState> LIVE = List.of(JourneyState.ACTIVE, JourneyState.WAITING);

    private final JourneyStateMachine machine;
    private final JourneyInstanceRepository journeys;
    private final CampaignRepository campaigns;
    private final CarePulseMetrics metrics;

    public JourneyLifecycle(JourneyStateMachine machine, JourneyInstanceRepository journeys,
                            CampaignRepository campaigns, CarePulseMetrics metrics) {
        this.machine = machine;
        this.journeys = journeys;
        this.campaigns = campaigns;
        this.metrics = metrics;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(JourneyInstance journey) {
        machine.apply(journey, JourneyState.COMPLETED);
        metrics.journeyCompleted();
        closeCampaignIfDone(journey.getCampaignId());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void suppress(JourneyInstance journey) {
        machine.apply(journey, JourneyState.SUPPRESSED);
        metrics.journeySuppressed();
        closeCampaignIfDone(journey.getCampaignId());
    }

    private void closeCampaignIfDone(UUID campaignId) {
        if (journeys.countByCampaignIdAndStateIn(campaignId, LIVE) == 0) {
            campaigns.findById(campaignId)
                    .filter(c -> c.getStatus() == CampaignStatus.RUNNING)
                    .ifPresent((Campaign c) -> c.setStatus(CampaignStatus.COMPLETED));
        }
    }
}
