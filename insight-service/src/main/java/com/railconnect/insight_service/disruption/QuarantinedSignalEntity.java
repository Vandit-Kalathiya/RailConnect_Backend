package com.railconnect.insight_service.disruption;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A signal that could not be interpreted.
 * <p>
 * Quarantined rather than dropped: a malformed producer would otherwise reduce disruption coverage
 * silently, and the only symptom would be passengers not being told about a disruption the platform
 * actually received a signal for.
 */
@Entity
@Table(name = "quarantined_signal")
@Getter
@Setter
@NoArgsConstructor
public class QuarantinedSignalEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    @Column(name = "topic", length = 120, nullable = false)
    private String topic;

    @Column(name = "reason", length = 300, nullable = false)
    private String reason;

    /** The raw payload, truncated to fit. Never logged, only stored for diagnosis. */
    @Column(name = "raw_payload", length = 4000)
    private String rawPayload;

    @Column(name = "partition_id")
    private Integer partitionId;

    @Column(name = "offset_id")
    private Long offsetId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public QuarantinedSignalEntity(String topic, String reason, String rawPayload,
                                   Integer partitionId, Long offsetId) {
        this.id = UUID.randomUUID().toString();
        this.topic = topic;
        this.reason = reason;
        this.rawPayload = rawPayload != null && rawPayload.length() > 4000
                ? rawPayload.substring(0, 4000)
                : rawPayload;
        this.partitionId = partitionId;
        this.offsetId = offsetId;
        this.createdAt = Instant.now();
    }
}
