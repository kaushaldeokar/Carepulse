package com.carepulse.suppression;

import jakarta.persistence.Entity;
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
@Table(name = "suppression_list")
@Getter
@Setter
@NoArgsConstructor
public class SuppressionList {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID patientId;
    private String reason;
    private Instant expiresAt;

    public SuppressionList(UUID patientId, String reason, Instant expiresAt) {
        this.patientId = patientId;
        this.reason = reason;
        this.expiresAt = expiresAt;
    }
}
