package com.carepulse.campaign;

import com.carepulse.campaign.CampaignService.CampaignView;
import com.carepulse.campaign.CampaignService.StepSpec;
import com.carepulse.channel.Channel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/campaigns")
public class CampaignController {

    public record StepRequest(@NotNull Channel channel, @NotBlank String templateId, @Min(0) int waitSeconds) {
    }

    public record CreateCampaignRequest(@NotBlank String name, @NotBlank String type,
                                        @NotEmpty List<@Valid StepRequest> steps) {
    }

    private final CampaignService service;

    public CampaignController(CampaignService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CampaignView create(@Valid @RequestBody CreateCampaignRequest r) {
        return service.create(r.name(), r.type(), r.steps().stream()
                .map(s -> new StepSpec(s.channel(), s.templateId(), s.waitSeconds())).toList());
    }

    @GetMapping
    public List<CampaignView> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public CampaignView get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/{id}/schedule")
    public CampaignView schedule(@PathVariable UUID id) {
        return service.schedule(id);
    }
}
