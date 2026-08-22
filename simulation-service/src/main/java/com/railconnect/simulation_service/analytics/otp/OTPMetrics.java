package com.railconnect.simulation_service.analytics.otp;

import com.railconnect.simulation_service.domain.train.TrainType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record OTPMetrics(
        UUID simulationId,
        int totalOperatedTrains,
        int onTimeTrains, // delay <= 5 min
        int minorDelayedTrains, // 6 - 15 min
        int majorDelayedTrains, // > 15 min
        int cancelledTrains,
        double overallOtpPercentage,
        double averageDelayMinutes,
        Map<TrainType, Double> trainTypeOtp,
        List<DelayCauseBreakdown> delayCauseBreakdown
) {}
