package com.carepulse.message;

import com.carepulse.channel.Channel;
import jakarta.persistence.Column;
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
@Table(name = "message")
@Getter
@Setter
@NoArgsConstructor
public class Message {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID journeyInstanceId;
    private UUID stepId;
    @Enumerated(EnumType.STRING)
    private Channel channel;
    @Column(unique = true)
    private String idempotencyKey;
    @Enumerated(EnumType.STRING)
    private MessageStatus status = MessageStatus.REQUESTED;
    private int attempt = 1;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    public Message(UUID journeyInstanceId, UUID stepId, Channel channel, String idempotencyKey, int attempt) {
        this.journeyInstanceId = journeyInstanceId;
        this.stepId = stepId;
        this.channel = channel;
        this.idempotencyKey = idempotencyKey;
        this.attempt = attempt;
    }

    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }
}
