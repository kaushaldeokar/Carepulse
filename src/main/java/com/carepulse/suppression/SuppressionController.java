package com.carepulse.suppression;

import com.carepulse.audit.AuditService;
import com.carepulse.common.NotFoundException;
import com.carepulse.preference.Patient;
import com.carepulse.preference.PatientRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.time.Clock;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Manage the do-not-contact list. Journeys of listed patients are suppressed at their next send. */
@RestController
@RequestMapping("/api/suppressions")
public class SuppressionController {

    public record SuppressRequest(@NotBlank String patientRef, String reason, @Positive Integer hours) {
    }

    private final PatientRepository patients;
    private final SuppressionListRepository suppressions;
    private final AuditService audit;
    private final Clock clock;

    public SuppressionController(PatientRepository patients, SuppressionListRepository suppressions,
                                 AuditService audit, Clock clock) {
        this.patients = patients;
        this.suppressions = suppressions;
        this.audit = audit;
        this.clock = clock;
    }

    /** `hours` omitted means suppressed until removed. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, String> add(@Valid @RequestBody SuppressRequest r) {
        Patient p = find(r.patientRef());
        var expires = r.hours() == null ? null : clock.instant().plusSeconds(r.hours() * 3600L);
        suppressions.save(new SuppressionList(p.getId(), r.reason(), expires));
        audit.record("SUPPRESSION_ADDED", "patient", r.patientRef());
        return Map.of("patientRef", r.patientRef());
    }

    @DeleteMapping("/{patientRef}")
    @Transactional
    public Map<String, Integer> remove(@PathVariable String patientRef) {
        int removed = suppressions.deleteAllForPatient(find(patientRef).getId());
        audit.record("SUPPRESSION_REMOVED", "patient", patientRef);
        return Map.of("removed", removed);
    }

    private Patient find(String ref) {
        return patients.findByPatientRef(ref).orElseThrow(() -> new NotFoundException("Unknown patient: " + ref));
    }
}
