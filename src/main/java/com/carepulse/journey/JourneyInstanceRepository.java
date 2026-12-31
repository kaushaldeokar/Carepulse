package com.carepulse.journey;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JourneyInstanceRepository extends JpaRepository<JourneyInstance, UUID> {

    @Query("select j.id from JourneyInstance j where j.state in :states and j.nextActionAt <= :now order by j.nextActionAt")
    List<UUID> findDueIds(@Param("states") Collection<JourneyState> states, @Param("now") Instant now, Pageable page);

    /** Row lock so the scheduler, other replicas, and patient actions never mutate a journey concurrently. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from JourneyInstance j where j.id = :id")
    Optional<JourneyInstance> findForUpdate(@Param("id") UUID id);

    List<JourneyInstance> findByPatientIdOrderByUpdatedAtDesc(UUID patientId);

    List<JourneyInstance> findByCampaignId(UUID campaignId, Pageable page);

    @Query("select j.id from JourneyInstance j where j.patientId = :patientId")
    List<UUID> findIdsByPatientId(@Param("patientId") UUID patientId);

    boolean existsByCampaignIdAndPatientId(UUID campaignId, UUID patientId);

    long countByCampaignIdAndStateIn(UUID campaignId, Collection<JourneyState> states);

    long countByState(JourneyState state);
}
