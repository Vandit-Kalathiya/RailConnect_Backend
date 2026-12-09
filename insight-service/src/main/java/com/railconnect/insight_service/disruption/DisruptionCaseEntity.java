package com.railconnect.insight_service.disruption;

import com.railconnect.insight_service.engagement.trigger.Severity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A versioned operational record of a disruption affecting a train.
 * <p>
 * Carries the deduplication key, the source and its freshness, and a monotonic {@code signalVersion}
 * so a late-arriving older signal cannot regress the case.
 */
@Entity
@Table(name = "disruption_case")
@Getter
@Setter
@NoArgsConstructor
public class DisruptionCaseEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    @Column(name = "source_event_id", length = 200, nullable = false)
    private String sourceEventId;

    @Column(name = "payload_hash", length = 64, nullable = false)
    private String payloadHash;

    @Column(name = "observed_at", nullable = false)
    private Instant observedAt;

    @Column(name = "train_number", length = 20, nullable = false)
    private String trainNumber;

    /**
     * Service date the disruption applies to.
     * <p>
     * Without this a delay would match every passenger who ever booked the train, rather than the
     * ones travelling on the affected day — the broad fan-out this engine exists to fix.
     */
    @Column(name = "journey_date")
    private LocalDate journeyDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "case_type", length = 30, nullable = false)
    private DisruptionCaseType caseType;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", length = 20, nullable = false)
    private Severity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private DisruptionStatus status;

    @Column(name = "delay_minutes")
    private Integer delayMinutes;

    @Column(name = "affected_from", length = 10)
    private String affectedFrom;

    @Column(name = "affected_to", length = 10)
    private String affectedTo;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "source", length = 80, nullable = false)
    private String source;

    @Column(name = "source_as_of")
    private Instant sourceAsOf;

    @Column(name = "signal_version", nullable = false)
    private long signalVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    /**
     * Applies a newer observation.
     *
     * @return true when applied, false when the incoming version is older than what is recorded
     */
    public boolean applyIfNewer(long incomingVersion, DisruptionStatus newStatus,
                                Severity newSeverity, Integer newDelayMinutes,
                                String description, Instant sourceAsOf, Instant now) {
        if (incomingVersion < signalVersion) {
            return false;
        }
        this.signalVersion = incomingVersion;
        this.status = newStatus;
        this.severity = newSeverity;
        this.delayMinutes = newDelayMinutes;
        this.description = description;
        this.sourceAsOf = sourceAsOf;
        this.updatedAt = now;
        return true;
    }
}
