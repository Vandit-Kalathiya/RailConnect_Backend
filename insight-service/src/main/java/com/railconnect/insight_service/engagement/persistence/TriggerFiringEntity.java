package com.railconnect.insight_service.engagement.persistence;

import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;

import static jakarta.persistence.EnumType.STRING;

/** Durable record of a fired trigger (10) - the "why", queryable for support/observability. */
@Entity
@Table(name = "trigger_firings")
public class TriggerFiringEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Enumerated(STRING)
    @Column(name = "trigger_type", nullable = false, length = 40)
    private TriggerType triggerType;

    @Column(name = "user_id", length = 36)
    private String userId;

    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    @Column(name = "event_id", length = 64)
    private String eventId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "match_context", nullable = false)
    private Map<String, Object> matchContext;

    @Column(name = "fired_at", nullable = false)
    private Instant firedAt;

    protected TriggerFiringEntity() {
    }

    public static TriggerFiringEntity from(TriggerMatch match, String correlationId) {
        TriggerFiringEntity entity = new TriggerFiringEntity();
        entity.id = match.triggerId();
        entity.triggerType = match.triggerType();
        entity.userId = match.userId();
        entity.correlationId = correlationId;
        entity.eventId = match.eventId();
        entity.matchContext = match.context();
        entity.firedAt = match.timestamp();
        return entity;
    }

    public String getId() {
        return id;
    }

    public TriggerType getTriggerType() {
        return triggerType;
    }

    public String getUserId() {
        return userId;
    }

    public Map<String, Object> getMatchContext() {
        return matchContext;
    }
}
