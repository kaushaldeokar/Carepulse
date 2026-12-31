package com.carepulse.audit;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditLogRepository repository;

    public AuditController(AuditLogRepository repository) {
        this.repository = repository;
    }

    /** The 50 most recent staff mutations. */
    @GetMapping
    public List<AuditLog> recent() {
        return repository.findTop50ByOrderByOccurredAtDesc();
    }
}
