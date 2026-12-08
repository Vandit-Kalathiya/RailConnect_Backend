package com.railconnect.insight_service.event.replay;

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

/**
 * Audit record for one operator-initiated replay.
 * <p>
 * Replay republishes historical events, so who did it, when, what was selected and what the outcome
 * was must be recorded independently of application logs — logs rotate, and an operator action that
 * re-sends production events needs a durable trail.
 */
@Entity
@Table(name = "replay_job")
@Getter
@Setter
@NoArgsConstructor
public class ReplayJobEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    /** Operator identity from the authenticated principal; never a client-supplied value. */
    @Column(name = "requested_by", length = 64, nullable = false)
    private String requestedBy;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", length = 20, nullable = false)
    private EventReplayService.ReplayScope scope;

    @Column(name = "scope_value", length = 200)
    private String scopeValue;

    @Column(name = "from_time")
    private Instant fromTime;

    @Column(name = "to_time")
    private Instant toTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private ReplayStatus status = ReplayStatus.REQUESTED;

    @Column(name = "events_matched", nullable = false)
    private int eventsMatched;

    @Column(name = "events_replayed", nullable = false)
    private int eventsReplayed;

    @Column(name = "error_message", length = 2000)
    private String errorMessage;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;
}
