package com.carepulse.dlq;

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
@Table(name = "dead_letter")
@Getter
@Setter
@NoArgsConstructor
public class DeadLetter {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID messageId;
    private String reason;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> payloadJson;
    private Instant createdAt = Instant.now();
    private Instant replayedAt;

    public DeadLetter(UUID messageId, String reason, Map<String, Object> payloadJson) {
        this.messageId = messageId;
        this.reason = reason;
        this.payloadJson = payloadJson;
    }
}
