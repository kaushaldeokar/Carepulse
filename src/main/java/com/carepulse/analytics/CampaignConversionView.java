package com.carepulse.analytics;

import java.util.Map;
import java.util.UUID;

public record CampaignConversionView(UUID campaignId, String name, String status,
                                     Map<String, Long> journeysByState, Map<String, Long> messagesByStatus,
                                     long totalJourneys, long convertedJourneys, double conversionRate) {
}
