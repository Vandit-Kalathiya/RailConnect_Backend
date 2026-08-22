package com.railconnect.simulation_service.ai.rag;

import com.railconnect.simulation_service.simulation.delay.DelayCause;

import java.util.UUID;

public record HistoricalIncidentPrecedent(
        UUID incidentId,
        String summary,
        DelayCause cause,
        String resolutionApplied,
        int delayRecoveredMinutes,
        double effectivenessScore,
        double similarityScore
) {}
