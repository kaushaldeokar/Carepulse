package com.carepulse.outbox;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "outbox_event")
@Getter
@Setter
@NoArgsConstructor
public class OutboxEvent {
    public static final String CAMPAIGN_SCHEDULED = "CAMPAIGN_SCHEDULED";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String eventType;
    private String aggregateId;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> payloadJson;
    private Instant createdAt = Instant.now();
    private Instant publishedAt;

    public OutboxEvent(String eventType, String aggregateId, Map<String, Object> payloadJson) {
        this.eventType = eventType;
        this.aggregateId = aggregateId;
        this.payloadJson = payloadJson;
    }
}
