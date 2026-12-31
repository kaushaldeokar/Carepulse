package com.carepulse.preference;

import com.carepulse.channel.Channel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientConsentRepository extends JpaRepository<PatientConsent, UUID> {

    List<PatientConsent> findByPatientId(UUID patientId);

    List<PatientConsent> findByPatientIdIn(java.util.Collection<UUID> patientIds);

    Optional<PatientConsent> findByPatientIdAndChannel(UUID patientId, Channel channel);
}
