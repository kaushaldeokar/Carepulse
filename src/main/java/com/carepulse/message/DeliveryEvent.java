package com.carepulse.message;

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
@Table(name = "delivery_event")
@Getter
@Setter
@NoArgsConstructor
public class DeliveryEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID messageId;
    @Enumerated(EnumType.STRING)
    private DeliveryEventType eventType;
    private Instant occurredAt = Instant.now();

    public DeliveryEvent(UUID messageId, DeliveryEventType eventType) {
        this.messageId = messageId;
        this.eventType = eventType;
    }
}
