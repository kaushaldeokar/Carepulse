package com.carepulse.preference;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PatientRepository extends JpaRepository<Patient, UUID> {

    Optional<Patient> findByPatientRef(String patientRef);

    List<Patient> findTop200ByOrderByCreatedAtDesc();

    boolean existsByPatientRef(String patientRef);

    /** Patients opted in to at least one of the channels and not currently on the suppression list. */
    @Query(value = """
            SELECT p.* FROM patient p
            WHERE EXISTS (SELECT 1 FROM patient_consent c
                          WHERE c.patient_id = p.id AND c.status = 'OPT_IN' AND c.channel IN (:channels))
              AND NOT EXISTS (SELECT 1 FROM suppression_list s
                              WHERE s.patient_id = p.id AND (s.expires_at IS NULL OR s.expires_at > now()))
            """, nativeQuery = true)
    List<Patient> findAudience(@Param("channels") Collection<String> channels);
}
