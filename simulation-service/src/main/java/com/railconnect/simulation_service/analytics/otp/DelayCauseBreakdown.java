package com.railconnect.simulation_service.analytics.otp;

import com.railconnect.simulation_service.simulation.delay.DelayCause;

public record DelayCauseBreakdown(
        DelayCause cause,
        int occurrences,
        int totalDelayMinutes,
        double percentageOfTotalDelay
) {}
