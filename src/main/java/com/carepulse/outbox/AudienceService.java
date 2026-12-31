package com.carepulse.outbox;

import com.carepulse.campaign.Campaign;
import com.carepulse.campaign.CampaignRepository;
import com.carepulse.campaign.CampaignStatus;
import com.carepulse.journey.JourneyInstance;
import com.carepulse.journey.JourneyInstanceRepository;
import com.carepulse.journey.JourneyStep;
import com.carepulse.journey.JourneyStepRepository;
import com.carepulse.preference.Patient;
import com.carepulse.preference.PatientRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Resolves who a scheduled campaign targets and creates their journeys. Idempotent per (campaign, patient). */
@Service
public class AudienceService {

    private static final Logger log = LoggerFactory.getLogger(AudienceService.class);

    private final CampaignRepository campaigns;
    private final JourneyStepRepository steps;
    private final PatientRepository patients;
    private final JourneyInstanceRepository journeys;
    private final Clock clock;

    public AudienceService(CampaignRepository campaigns, JourneyStepRepository steps, PatientRepository patients,
                           JourneyInstanceRepository journeys, Clock clock) {
        this.campaigns = campaigns;
        this.steps = steps;
        this.patients = patients;
        this.journeys = journeys;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public int resolve(UUID campaignId) {
        Campaign campaign = campaigns.findForUpdate(campaignId).orElseThrow();
        if (campaign.getStatus() != CampaignStatus.SCHEDULED) {
            return 0;
        }
        List<JourneyStep> campaignSteps = steps.findByCampaignIdOrderByStepOrder(campaignId);
        List<String> channels = campaignSteps.stream().map(s -> s.getChannel().name()).distinct()
                .collect(Collectors.toList());
        Instant firstAction = clock.instant().plusSeconds(campaignSteps.get(0).getWaitSeconds());

        int created = 0;
        for (Patient patient : patients.findAudience(channels)) {
            if (!journeys.existsByCampaignIdAndPatientId(campaignId, patient.getId())) {
                journeys.save(new JourneyInstance(campaignId, patient.getId(), firstAction));
                created++;
            }
        }
        campaign.setStatus(created > 0 ? CampaignStatus.RUNNING : CampaignStatus.COMPLETED);
        log.info("Campaign {} audience resolved: {} journeys", campaignId, created);
        return created;
    }
}
