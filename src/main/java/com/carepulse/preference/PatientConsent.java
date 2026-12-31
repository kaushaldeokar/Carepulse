package com.carepulse.preference;

import com.carepulse.channel.Channel;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "patient_consent")
@Getter
@Setter
@NoArgsConstructor
public class PatientConsent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID patientId;
    @Enumerated(EnumType.STRING)
    private Channel channel;
    @Enumerated(EnumType.STRING)
    private ConsentStatus status;
    private Instant updatedAt = Instant.now();

    public PatientConsent(UUID patientId, Channel channel, ConsentStatus status) {
        this.patientId = patientId;
        this.channel = channel;
        this.status = status;
    }
}
