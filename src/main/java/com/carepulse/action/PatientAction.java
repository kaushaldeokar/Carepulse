package com.carepulse.action;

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
@Table(name = "patient_action")
@Getter
@Setter
@NoArgsConstructor
public class PatientAction {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID patientId;
    @Enumerated(EnumType.STRING)
    private ActionType actionType;
    private String referenceId;
    private Instant occurredAt = Instant.now();

    public PatientAction(UUID patientId, ActionType actionType, String referenceId) {
        this.patientId = patientId;
        this.actionType = actionType;
        this.referenceId = referenceId;
    }
}
