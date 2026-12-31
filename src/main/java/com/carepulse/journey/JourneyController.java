package com.carepulse.journey;

import com.carepulse.channel.Channel;
import com.carepulse.common.NotFoundException;
import com.carepulse.message.MessageRepository;
import com.carepulse.message.MessageStatus;
import com.carepulse.preference.Patient;
import com.carepulse.preference.PatientRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/journeys")
public class JourneyController {

    public record MessageView(UUID id, Channel channel, MessageStatus status, int attempt, Instant createdAt) {
    }

    public record JourneyView(UUID id, UUID campaignId, JourneyState state, int currentStep, Instant nextActionAt,
                              List<MessageView> messages) {
    }

    private final PatientRepository patients;
    private final JourneyInstanceRepository journeys;
    private final JourneyStepRepository steps;
    private final MessageRepository messages;

    public JourneyController(PatientRepository patients, JourneyInstanceRepository journeys,
                             JourneyStepRepository steps, MessageRepository messages) {
        this.patients = patients;
        this.journeys = journeys;
        this.steps = steps;
        this.messages = messages;
    }

    public record JourneyRow(UUID id, String patientRef, UUID campaignId, JourneyState state, int currentStep,
                             long totalSteps, Instant nextActionAt, List<MessageView> messages) {
    }

    /** Most recently updated journeys (max 200), optionally for one campaign. Feeds the live UI. */
    @GetMapping
    @Transactional(readOnly = true)
    public List<JourneyRow> recent(@RequestParam(required = false) UUID campaignId) {
        PageRequest page = PageRequest.of(0, 200, Sort.by(Sort.Direction.DESC, "updatedAt"));
        List<JourneyInstance> rows = campaignId == null
                ? journeys.findAll(page).getContent()
                : journeys.findByCampaignId(campaignId, page);

        Map<UUID, String> refs = new HashMap<>();
        patients.findAllById(rows.stream().map(JourneyInstance::getPatientId).distinct().toList())
                .forEach(p -> refs.put(p.getId(), p.getPatientRef()));
        Map<UUID, List<MessageView>> byJourney = new HashMap<>();
        messages.findByJourneyInstanceIdInOrderByCreatedAt(rows.stream().map(JourneyInstance::getId).toList())
                .forEach(m -> byJourney.computeIfAbsent(m.getJourneyInstanceId(), k -> new ArrayList<>())
                        .add(new MessageView(m.getId(), m.getChannel(), m.getStatus(), m.getAttempt(),
                                m.getCreatedAt())));
        Map<UUID, Long> stepCounts = new HashMap<>();

        return rows.stream().map(j -> new JourneyRow(j.getId(), refs.get(j.getPatientId()), j.getCampaignId(),
                j.getState(), j.getCurrentStep(),
                stepCounts.computeIfAbsent(j.getCampaignId(), steps::countByCampaignId),
                j.getNextActionAt(), byJourney.getOrDefault(j.getId(), List.of()))).toList();
    }

    @GetMapping("/{patientRef}")
    @Transactional(readOnly = true)
    public List<JourneyView> forPatient(@PathVariable String patientRef) {
        Patient patient = patients.findByPatientRef(patientRef)
                .orElseThrow(() -> new NotFoundException("Unknown patient: " + patientRef));
        return journeys.findByPatientIdOrderByUpdatedAtDesc(patient.getId()).stream()
                .map(j -> new JourneyView(j.getId(), j.getCampaignId(), j.getState(), j.getCurrentStep(),
                        j.getNextActionAt(),
                        messages.findByJourneyInstanceIdOrderByCreatedAt(j.getId()).stream()
                                .map(m -> new MessageView(m.getId(), m.getChannel(), m.getStatus(), m.getAttempt(),
                                        m.getCreatedAt()))
                                .toList()))
                .toList();
    }
}
