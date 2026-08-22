package com.railconnect.simulation_service.controller.dto;

import com.railconnect.simulation_service.simulation.delay.DelayCause;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record IndexIncidentRequest(
        @NotBlank(message = "Incident summary is required")
        String summary,
        @NotNull(message = "Delay cause is required")
        DelayCause cause,
        String sectionCode,
        String stationCode,
        @NotBlank(message = "Resolution applied is required")
        String resolutionApplied,
        int delayRecoveredMinutes,
        Double effectivenessScore
) {}
