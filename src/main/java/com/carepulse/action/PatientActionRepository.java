package com.carepulse.action;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientActionRepository extends JpaRepository<PatientAction, UUID> {
}
