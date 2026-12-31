package com.carepulse.preference;

import jakarta.persistence.Column;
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
@Table(name = "patient")
@Getter
@Setter
@NoArgsConstructor
public class Patient {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "patient_ref", nullable = false, unique = true)
    private String patientRef;
    private byte[] firstNameEnc;
    private byte[] lastNameEnc;
    private byte[] emailEnc;
    private byte[] phoneEnc;
    private String timezone = "UTC";
    private Instant createdAt = Instant.now();
}
