package com.carepulse.dlq;

import com.carepulse.dlq.DlqService.ReplayResult;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dlq")
public class DlqController {

    public record DeadLetterView(UUID id, UUID messageId, String channel, String reason, Instant createdAt,
                                 Instant replayedAt) {
    }

    private final DlqService service;
    private final DeadLetterRepository repository;

    public DlqController(DlqService service, DeadLetterRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    @GetMapping
    public List<DeadLetterView> list() {
        return repository.findTop50ByOrderByCreatedAtDesc().stream()
                .map(d -> new DeadLetterView(d.getId(), d.getMessageId(),
                        d.getPayloadJson() == null ? null : String.valueOf(d.getPayloadJson().get("channel")),
                        d.getReason(), d.getCreatedAt(), d.getReplayedAt()))
                .toList();
    }

    @PostMapping("/{id}/replay")
    public ReplayResult replay(@PathVariable UUID id) {
        return service.replay(id);
    }
}
