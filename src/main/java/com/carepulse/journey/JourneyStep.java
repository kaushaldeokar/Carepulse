package com.carepulse.journey;

import com.carepulse.channel.Channel;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "journey_step")
@Getter
@Setter
@NoArgsConstructor
public class JourneyStep {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID campaignId;
    private int stepOrder;
    @Enumerated(EnumType.STRING)
    private Channel channel;
    private String templateId;
    /** Delay applied before this step runs (relative to the previous step). */
    private int waitSeconds;

    public JourneyStep(UUID campaignId, int stepOrder, Channel channel, String templateId, int waitSeconds) {
        this.campaignId = campaignId;
        this.stepOrder = stepOrder;
        this.channel = channel;
        this.templateId = templateId;
        this.waitSeconds = waitSeconds;
    }
}
