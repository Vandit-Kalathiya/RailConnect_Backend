package com.railconnect.simulation_service.analytics.postmortem;

import com.railconnect.simulation_service.analytics.energy.EnergyMetrics;
import com.railconnect.simulation_service.analytics.otp.OTPMetrics;

import java.util.UUID;

public record ScenarioComparisonResult(
        UUID baselineSimulationId,
        UUID comparisonSimulationId,
        OTPMetrics baselineOtp,
        OTPMetrics comparisonOtp,
        double otpDeltaPercentage, // e.g. +4.5%
        double averageDelayDeltaMinutes, // e.g. -3.2 min
        EnergyMetrics baselineEnergy,
        EnergyMetrics comparisonEnergy,
        double energyDeltaKwh,
        String executiveSummary
) {}
