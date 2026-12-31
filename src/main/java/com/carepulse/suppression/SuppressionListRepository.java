package com.carepulse.suppression;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SuppressionListRepository extends JpaRepository<SuppressionList, UUID> {

    @Query("select count(s) > 0 from SuppressionList s "
            + "where s.patientId = :patientId and (s.expiresAt is null or s.expiresAt > :now)")
    boolean isSuppressed(@Param("patientId") UUID patientId, @Param("now") Instant now);

    @Modifying
    @Query("delete from SuppressionList s where s.patientId = :patientId")
    int deleteAllForPatient(@Param("patientId") UUID patientId);
}
