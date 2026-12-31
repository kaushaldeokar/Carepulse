package com.carepulse.journey;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JourneyStepRepository extends JpaRepository<JourneyStep, UUID> {

    List<JourneyStep> findByCampaignIdOrderByStepOrder(UUID campaignId);

    long countByCampaignId(UUID campaignId);
}
