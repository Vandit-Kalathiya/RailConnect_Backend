package com.railconnect.simulation_service.dispatch.rules;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
public class HeadwayValidator {

    public boolean isHeadwayMaintained(Instant lastDepartureTime, Instant nextDepartureTime, Duration minHeadway) {
        if (lastDepartureTime == null || nextDepartureTime == null || minHeadway == null) {
            return true;
        }
        Duration separation = Duration.between(lastDepartureTime, nextDepartureTime).abs();
        return !separation.minus(minHeadway).isNegative();
    }
}
