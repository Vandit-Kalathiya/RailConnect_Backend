package com.railconnect.insight_service.journey.timeline;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * How far a journey's timeline projection has been advanced.
 * <p>
 * Stored separately from the milestone rows so an out-of-order event can be rejected by comparing
 * one number, rather than by inspecting every milestone. Without it, deciding "is this event older
 * than what I have?" would require reading the whole projection on every event.
 */
@Entity
@Table(name = "journey_timeline_cursor")
@Getter
@Setter
@NoArgsConstructor
public class TimelineCursorEntity {

    @Id
    @Column(name = "journey_id", length = 36, nullable = false)
    private String journeyId;

    @Column(name = "user_id", length = 36)
    private String userId;

    /** The highest aggregate version applied so far. */
    @Column(name = "aggregate_version", nullable = false)
    private long aggregateVersion;

    /** Last applied event id, so a duplicate can be recognised even at the same version. */
    @Column(name = "last_event_id", length = 200)
    private String lastEventId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public TimelineCursorEntity(String journeyId, String userId) {
        this.journeyId = journeyId;
        this.userId = userId;
        this.aggregateVersion = 0;
        this.updatedAt = Instant.now();
    }
}
