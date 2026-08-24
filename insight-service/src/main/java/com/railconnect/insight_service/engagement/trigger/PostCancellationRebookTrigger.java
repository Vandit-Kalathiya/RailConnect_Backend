package com.railconnect.insight_service.engagement.trigger;

import com.railconnect.insight_service.engagement.activity.ActivityEvent;
import com.railconnect.insight_service.engagement.aggregation.UserActivityContext;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * Fires on {@code BookingCancelled} when the cancellation wasn't operationally caused (06).
 * "Alternate trains exist" is checked in candidate generation (07), never here - {@code matches()}
 * must stay a pure function with no network calls.
 * <p>
 * <b>Resolved ambiguity:</b> {@code booking-service} today only exposes a user-initiated
 * cancellation endpoint (no delay/operational forced-cancellation flow exists in the current
 * codebase) - every {@code BookingCancelled} event is therefore voluntary by construction. The
 * optional {@code cancellationReason} payload field is still honoured if present, so this
 * trigger degrades correctly the day an operational-cause cancellation flow is added.
 */
@Component
public class PostCancellationRebookTrigger implements RecommendationTrigger {

    private static final Set<String> OPERATIONAL_REASONS = Set.of("DELAY", "OPERATIONAL", "TRAIN_CANCELLED", "TRAIN_DIVERTED");

    @Override
    public boolean matches(ActivityEvent event, UserActivityContext context) {
        if (!"BookingCancelled".equals(event.eventType()) || context.userId() == null) {
            return false;
        }
        String reason = event.payloadString("cancellationReason");
        return reason == null || !OPERATIONAL_REASONS.contains(reason.toUpperCase());
    }

    @Override
    public TriggerMatch buildMatch(ActivityEvent event, UserActivityContext context) {
        return TriggerMatch.of(TriggerType.POST_CANCELLATION_REBOOK, priority(), event.eventId(), context.userId(), event.occurredAt(),
                Map.of("trainNumber", String.valueOf(event.entityId())));
    }

    @Override
    public TriggerType type() {
        return TriggerType.POST_CANCELLATION_REBOOK;
    }

    @Override
    public Severity priority() {
        return Severity.STANDARD;
    }
}
