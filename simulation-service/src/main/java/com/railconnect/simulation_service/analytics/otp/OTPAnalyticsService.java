package com.railconnect.simulation_service.analytics.otp;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.domain.train.TrainType;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DelayEventRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.simulation.delay.DelayCause;
import com.railconnect.simulation_service.simulation.delay.DelayEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OTPAnalyticsService {

    private final TrainOperationRepository trainOperationRepository;
    private final DelayEventRepository delayEventRepository;
    private final MasterCatalogService masterCatalogService;

    public OTPMetrics calculateOTPMetrics(UUID simulationId) {
        List<TrainOperation> operations = trainOperationRepository.findBySimulationId(simulationId);
        List<DelayEvent> delayEvents = delayEventRepository.findBySimulationId(simulationId);

        if (operations.isEmpty()) {
            return new OTPMetrics(simulationId, 0, 0, 0, 0, 0, 100.0, 0.0, Map.of(), List.of());
        }

        int total = operations.size();
        int onTime = 0;
        int minorDelay = 0;
        int majorDelay = 0;
        int cancelled = 0;
        int totalDelayMinutes = 0;

        Map<TrainType, int[]> typeStats = new EnumMap<>(TrainType.class); // [onTime, total]

        for (TrainOperation op : operations) {
            TrainType type = mapTrainType(op.getTrainType());
            typeStats.putIfAbsent(type, new int[]{0, 0});
            typeStats.get(type)[1]++;

            if (op.getState() == TrainLifecycleState.CANCELLED) {
                cancelled++;
                continue;
            }

            int delay = op.getDelayMinutes();
            totalDelayMinutes += delay;

            if (delay <= 5) {
                onTime++;
                typeStats.get(type)[0]++;
            } else if (delay <= 15) {
                minorDelay++;
            } else {
                majorDelay++;
            }
        }

        double overallOtp = total > 0 ? (onTime * 100.0 / total) : 100.0;
        double avgDelay = total > 0 ? ((double) totalDelayMinutes / total) : 0.0;

        Map<TrainType, Double> trainTypeOtp = new EnumMap<>(TrainType.class);
        for (Map.Entry<TrainType, int[]> entry : typeStats.entrySet()) {
            int ot = entry.getValue()[0];
            int tot = entry.getValue()[1];
            double otp = tot > 0 ? (ot * 100.0 / tot) : 100.0;
            trainTypeOtp.put(entry.getKey(), Math.round(otp * 100.0) / 100.0);
        }

        // Delay Cause Breakdown
        Map<DelayCause, int[]> causeMap = new HashMap<>(); // [occurrences, sumMinutes]
        int sumEventDelay = 0;

        for (DelayEvent evt : delayEvents) {
            causeMap.putIfAbsent(evt.getCause(), new int[]{0, 0});
            causeMap.get(evt.getCause())[0]++;
            causeMap.get(evt.getCause())[1] += evt.getDelayMinutes();
            sumEventDelay += evt.getDelayMinutes();
        }

        List<DelayCauseBreakdown> breakdown = new ArrayList<>();
        for (Map.Entry<DelayCause, int[]> entry : causeMap.entrySet()) {
            int occ = entry.getValue()[0];
            int mins = entry.getValue()[1];
            double pct = sumEventDelay > 0 ? (mins * 100.0 / sumEventDelay) : 0.0;
            breakdown.add(new DelayCauseBreakdown(entry.getKey(), occ, mins, Math.round(pct * 100.0) / 100.0));
        }

        return new OTPMetrics(
                simulationId,
                total,
                onTime,
                minorDelay,
                majorDelay,
                cancelled,
                Math.round(overallOtp * 100.0) / 100.0,
                Math.round(avgDelay * 100.0) / 100.0,
                trainTypeOtp,
                breakdown
        );
    }

    private TrainType mapTrainType(String typeStr) {
        if (typeStr == null) return TrainType.EXPRESS;
        try {
            return TrainType.valueOf(typeStr.toUpperCase());
        } catch (Exception e) {
            return TrainType.EXPRESS;
        }
    }
}
