package com.railconnect.payment_service.observability;

import com.railconnect.common.context.CorrelationContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Audit logger emitting structured audit entries for financial lifecycle events and state transitions.
 */
@Component
public class AuditLogger {

    private static final Logger log = LoggerFactory.getLogger("AUDIT.PAYMENT");

    public void logStateTransition(String entityType, String entityId, String fromState, String toState, String actor, String reason) {
        String correlationId = CorrelationContext.getCorrelationId();
        log.info("[AUDIT] timestamp={} correlationId={} entityType={} entityId={} fromState={} toState={} actor={} reason={}",
                Instant.now(), correlationId, entityType, entityId, fromState, toState, actor, reason);
    }
}
