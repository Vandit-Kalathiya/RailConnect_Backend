package com.railconnect.insight_service.journey.timeline;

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
import java.util.UUID;

/**
 * One milestone on a journey timeline.
 * <p>
 * The row carries {@code aggregateVersion} because the projection is rebuilt from an event stream:
 * an event older than what has already been applied must not overwrite a newer state. That guard is
 * what makes duplicate and out-of-order delivery safe rather than a source of regressions.
 */
@Entity
@Table(name = "journey_timeline_item")
@Getter
@Setter
@NoArgsConstructor
public class TimelineItemEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    @Column(name = "journey_id", length = 36, nullable = false)
    private String journeyId;

    /** Denormalised owner so an owner-scoped read needs no call back to booking-service. */
    @Column(name = "user_id", length = 36)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "milestone", length = 40, nullable = false)
    private TimelineMilestone milestone;

    @Enumerated(EnumType.STRING)
    @Column(name = "time_kind", length = 20, nullable = false)
    private TimeKind timeKind;

    /** Always UTC; IST presentation is a rendering concern. */
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "station_code", length = 10)
    private String stationCode;

    @Column(name = "platform", length = 10)
    private String platform;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "source", length = 80, nullable = false)
    private String source;

    @Column(name = "source_as_of")
    private Instant sourceAsOf;

    /** Monotonic guard against out-of-order and duplicate events. */
    @Column(name = "aggregate_version", nullable = false)
    private long aggregateVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    /**
     * Applies a newer observation of this milestone.
     *
     * @return true when applied, false when the incoming version is not newer and was ignored
     */
    public boolean applyIfNewer(long incomingVersion, TimeKind kind, Instant occurredAt,
                                String stationCode, String platform, String description,
                                String source, Instant sourceAsOf, Instant now) {
        if (incomingVersion < aggregateVersion) {
            return false;
        }
        this.aggregateVersion = incomingVersion;
        this.timeKind = kind;
        this.occurredAt = occurredAt;
        this.stationCode = stationCode;
        this.platform = platform;
        this.description = description;
        this.source = source;
        this.sourceAsOf = sourceAsOf;
        this.updatedAt = now;
        return true;
    }
}
