package com.railconnect.simulation_service.analytics.postmortem;

import com.railconnect.simulation_service.analytics.energy.EnergyMetrics;
import com.railconnect.simulation_service.analytics.otp.OTPMetrics;

import java.util.List;
import java.util.UUID;

public record PostMortemReport(
        UUID simulationId,
        String simulationName,
        OTPMetrics otpMetrics,
        EnergyMetrics energyMetrics,
        int totalAutopilotDecisions,
        int totalOperatorOverrides,
        double autopilotAdoptionRate,
        int totalDelayMinutesRecovered,
        List<BottleneckSection> topBottlenecks,
        List<String> keyRecommendations
) {}
