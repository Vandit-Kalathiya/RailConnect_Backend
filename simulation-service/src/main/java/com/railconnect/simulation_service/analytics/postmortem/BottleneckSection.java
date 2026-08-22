package com.railconnect.simulation_service.analytics.postmortem;

import java.util.UUID;

public record BottleneckSection(
        UUID sectionId,
        String sectionCode,
        int totalConflicts,
        int totalDelayMinutesAccumulated,
        double congestionIndex // 0.0 to 1.0
) {}
