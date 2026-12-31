package com.carepulse.journey;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "journey_instance")
@Getter
@Setter
@NoArgsConstructor
public class JourneyInstance {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID campaignId;
    private UUID patientId;
    private int currentStep;
    @Enumerated(EnumType.STRING)
    private JourneyState state = JourneyState.ACTIVE;
    private Instant nextActionAt;
    private Instant updatedAt = Instant.now();

    public JourneyInstance(UUID campaignId, UUID patientId, Instant nextActionAt) {
        this.campaignId = campaignId;
        this.patientId = patientId;
        this.nextActionAt = nextActionAt;
    }

    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }
}
