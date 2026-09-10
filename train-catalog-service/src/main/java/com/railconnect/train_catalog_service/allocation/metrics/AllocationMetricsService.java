package com.railconnect.train_catalog_service.allocation.metrics;

import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationResult;
import com.railconnect.train_catalog_service.allocation.optimization.AllocationStrategy;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class AllocationMetricsService {

    private final MeterRegistry meterRegistry;
    private final StructuredAllocationLogger structuredLogger;

    public AllocationMetricsService(MeterRegistry meterRegistry, StructuredAllocationLogger structuredLogger) {
        this.meterRegistry = meterRegistry;
        this.structuredLogger = structuredLogger;
    }

    public void recordSuccess(
        SeatAllocationRequest req,
        SeatAllocationResult result,
        AllocationStrategy strategy,
        long elapsedNanos
    ) {
        int paxCount = req.passengers() != null ? req.passengers().size() : 1;
        String stratName = strategy != null ? strategy.name() : "UNKNOWN";

        if (meterRegistry != null) {
            meterRegistry.timer("allocation.latency", "strategy", stratName, "passengerCount", String.valueOf(paxCount))
                .record(elapsedNanos, TimeUnit.NANOSECONDS);

            meterRegistry.counter("allocation.quality", "quality", result.quality().name()).increment();
            meterRegistry.counter("allocation.strategy.requests", "strategy", stratName, "passengerCount", String.valueOf(paxCount)).increment();

            if (paxCount <= 4 && ("CP_SAT_FALLBACK".equals(stratName) || "COMPLEX_5_6".equals(stratName))) {
                meterRegistry.counter("allocation.strategy.heavy_path_violation", "passengerCount", String.valueOf(paxCount)).increment();
            }
        }

        if (structuredLogger != null) {
            structuredLogger.logSuccess(req, result, stratName, TimeUnit.NANOSECONDS.toMillis(elapsedNanos));
        }
    }

    public void recordConflictRetry(SeatAllocationRequest req, int attempt) {
        if (meterRegistry != null) {
            meterRegistry.counter("allocation.reservation.conflict").increment();
        }
    }

    public void recordFailure(SeatAllocationRequest req, String reason) {
        if (meterRegistry != null) {
            meterRegistry.counter("allocation.failure", "reason", reason).increment();
        }
        if (structuredLogger != null) {
            structuredLogger.logFailure(req, reason);
        }
    }

    public void recordFallback(String fromStrategy, String toStrategy) {
        if (meterRegistry != null) {
            meterRegistry.counter("allocation.strategy.fallback", "from", fromStrategy, "to", toStrategy).increment();
        }
    }
}
