package com.railconnect.train_catalog_service.allocation.metrics;

import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class StructuredAllocationLogger {

    private static final Logger log = LoggerFactory.getLogger(StructuredAllocationLogger.class);

    public void logSuccess(
        SeatAllocationRequest req,
        SeatAllocationResult result,
        String strategy,
        long elapsedMs
    ) {
        String correlationId = req.bookingContext() != null ? req.bookingContext().idempotencyKey() : "NONE";
        int paxCount = req.passengers() != null ? req.passengers().size() : 0;
        int assignedCount = result.assignments() != null ? result.assignments().size() : 0;

        log.info("seat_allocation_success correlationId={} requestId={} trainOperationId={} strategy={} paxCount={} assignedCount={} quality={} elapsedMs={}",
            correlationId, req.requestId(), req.trainOperationId(), strategy, paxCount, assignedCount, result.quality(), elapsedMs);
    }

    public void logFailure(SeatAllocationRequest req, String reason) {
        String correlationId = req.bookingContext() != null ? req.bookingContext().idempotencyKey() : "NONE";
        log.warn("seat_allocation_failure correlationId={} requestId={} trainOperationId={} reason={}",
            correlationId, req.requestId(), req.trainOperationId(), reason);
    }
}
