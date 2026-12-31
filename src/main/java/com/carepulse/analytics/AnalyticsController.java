package com.carepulse.analytics;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AnalyticsService service;

    public AnalyticsController(AnalyticsService service) {
        this.service = service;
    }

    @GetMapping("/campaigns/{id}")
    public CampaignConversionView campaign(@PathVariable UUID id) {
        return service.campaign(id);
    }

    @GetMapping("/drop-offs")
    public List<DropOffView> dropOffs(@RequestParam(defaultValue = "2") int minTouches) {
        return service.dropOffs(minTouches);
    }
}
