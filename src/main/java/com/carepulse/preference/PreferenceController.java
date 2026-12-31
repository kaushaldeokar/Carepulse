package com.carepulse.preference;

import com.carepulse.channel.Channel;
import com.carepulse.preference.PreferenceService.PatientSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PreferenceController {

    public record CreatePatientRequest(@NotBlank String patientRef, @NotBlank String firstName, String lastName,
                                       @Email String email, String phone, String timezone,
                                       Map<Channel, ConsentStatus> consents) {
    }

    public record UpdateConsentsRequest(@NotEmpty Map<Channel, ConsentStatus> consents) {
    }

    private final PreferenceService service;

    public PreferenceController(PreferenceService service) {
        this.service = service;
    }

    @PostMapping("/patients")
    @ResponseStatus(HttpStatus.CREATED)
    public PatientSummary create(@Valid @RequestBody CreatePatientRequest r) {
        return service.createPatient(r.patientRef(), r.firstName(), r.lastName(), r.email(), r.phone(),
                r.timezone(), r.consents());
    }

    @GetMapping("/patients")
    public java.util.List<PatientSummary> list() {
        return service.list();
    }

    @GetMapping("/preferences/{patientRef}")
    public PatientSummary get(@PathVariable String patientRef) {
        return service.get(patientRef);
    }

    @PutMapping("/preferences/{patientRef}")
    public PatientSummary update(@PathVariable String patientRef, @Valid @RequestBody UpdateConsentsRequest r) {
        return service.update(patientRef, r.consents());
    }
}
