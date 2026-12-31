package com.carepulse.preference;

import com.carepulse.audit.AuditService;
import com.carepulse.channel.Channel;
import com.carepulse.common.ConflictException;
import com.carepulse.common.NotFoundException;
import com.carepulse.common.PiiEncryptor;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PreferenceService {

    public record PatientSummary(String patientRef, String timezone, Map<Channel, ConsentStatus> consents) {
    }

    private final PatientRepository patients;
    private final PatientConsentRepository consents;
    private final PiiEncryptor encryptor;
    private final AuditService audit;

    public PreferenceService(PatientRepository patients, PatientConsentRepository consents,
                             PiiEncryptor encryptor, AuditService audit) {
        this.patients = patients;
        this.consents = consents;
        this.encryptor = encryptor;
        this.audit = audit;
    }

    @Transactional
    public PatientSummary createPatient(String patientRef, String firstName, String lastName, String email,
                                        String phone, String timezone, Map<Channel, ConsentStatus> initialConsents) {
        if (patients.existsByPatientRef(patientRef)) {
            throw new ConflictException("Patient already exists: " + patientRef);
        }
        Patient p = new Patient();
        p.setPatientRef(patientRef);
        p.setFirstNameEnc(encryptor.encrypt(firstName));
        p.setLastNameEnc(encryptor.encrypt(lastName));
        p.setEmailEnc(encryptor.encrypt(email));
        p.setPhoneEnc(encryptor.encrypt(phone));
        p.setTimezone(validZone(timezone));
        patients.save(p);
        if (initialConsents != null) {
            initialConsents.forEach((ch, st) -> consents.save(new PatientConsent(p.getId(), ch, st)));
        }
        audit.record("PATIENT_CREATED", "patient", patientRef);
        return summary(p);
    }

    @Transactional(readOnly = true)
    public PatientSummary get(String patientRef) {
        return summary(find(patientRef));
    }

    @Transactional(readOnly = true)
    public java.util.List<PatientSummary> list() {
        java.util.List<Patient> all = patients.findTop200ByOrderByCreatedAtDesc();
        Map<java.util.UUID, Map<Channel, ConsentStatus>> byPatient = new java.util.HashMap<>();
        consents.findByPatientIdIn(all.stream().map(Patient::getId).toList()).forEach(c ->
                byPatient.computeIfAbsent(c.getPatientId(), k -> new EnumMap<>(Channel.class))
                        .put(c.getChannel(), c.getStatus()));
        return all.stream().map(p -> new PatientSummary(p.getPatientRef(), p.getTimezone(),
                byPatient.getOrDefault(p.getId(), new EnumMap<>(Channel.class)))).toList();
    }

    @Transactional
    public PatientSummary update(String patientRef, Map<Channel, ConsentStatus> updates) {
        Patient p = find(patientRef);
        updates.forEach((channel, status) -> {
            PatientConsent c = consents.findByPatientIdAndChannel(p.getId(), channel)
                    .orElseGet(() -> new PatientConsent(p.getId(), channel, status));
            c.setStatus(status);
            c.setUpdatedAt(java.time.Instant.now());
            consents.save(c);
        });
        audit.record("CONSENT_UPDATED", "patient", patientRef);
        return summary(p);
    }

    private Patient find(String patientRef) {
        return patients.findByPatientRef(patientRef)
                .orElseThrow(() -> new NotFoundException("Unknown patient: " + patientRef));
    }

    private PatientSummary summary(Patient p) {
        Map<Channel, ConsentStatus> map = new EnumMap<>(Channel.class);
        consents.findByPatientId(p.getId()).forEach(c -> map.put(c.getChannel(), c.getStatus()));
        return new PatientSummary(p.getPatientRef(), p.getTimezone(), map);
    }

    private static String validZone(String tz) {
        if (tz == null || tz.isBlank()) {
            return "UTC";
        }
        try {
            return ZoneId.of(tz).getId();
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Invalid timezone: " + tz);
        }
    }
}
