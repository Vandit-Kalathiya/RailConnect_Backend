package com.railconnect.simulation_service.analytics.postmortem;

import com.railconnect.simulation_service.analytics.energy.EnergyAnalyticsService;
import com.railconnect.simulation_service.analytics.energy.EnergyMetrics;
import com.railconnect.simulation_service.analytics.otp.OTPAnalyticsService;
import com.railconnect.simulation_service.analytics.otp.OTPMetrics;
import com.railconnect.simulation_service.dispatch.DispatchDecision;
import com.railconnect.simulation_service.domain.exception.SimulationDomainException;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DelayEventRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DispatchDecisionRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.simulation.delay.DelayEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PostMortemEngine {

    private final SimulationRepository simulationRepository;
    private final OTPAnalyticsService otpAnalyticsService;
    private final EnergyAnalyticsService energyAnalyticsService;
    private final DispatchDecisionRepository dispatchDecisionRepository;
    private final DelayEventRepository delayEventRepository;

    public PostMortemReport generateReport(UUID simulationId) {
        Simulation sim = simulationRepository.findById(simulationId)
                .orElseThrow(() -> new SimulationDomainException("Simulation not found: " + simulationId));

        OTPMetrics otp = otpAnalyticsService.calculateOTPMetrics(simulationId);
        EnergyMetrics energy = energyAnalyticsService.calculateEnergyMetrics(simulationId);
        List<DispatchDecision> decisions = dispatchDecisionRepository.findBySimulationIdOrderByCreatedAtDesc(simulationId);
        List<DelayEvent> delays = delayEventRepository.findBySimulationId(simulationId);

        int autopilotCount = 0;
        int operatorCount = 0;

        for (DispatchDecision d : decisions) {
            if ("AUTOPILOT".equalsIgnoreCase(d.getActor())) {
                autopilotCount++;
            } else {
                operatorCount++;
            }
        }

        int totalDecisions = autopilotCount + operatorCount;
        double adoption = totalDecisions > 0 ? (autopilotCount * 100.0 / totalDecisions) : 100.0;

        // Bottleneck Analysis
        Map<UUID, int[]> sectionDelays = new HashMap<>(); // [count, sumDelay]
        for (DelayEvent evt : delays) {
            if (evt.getAffectedSectionId() != null) {
                sectionDelays.putIfAbsent(evt.getAffectedSectionId(), new int[]{0, 0});
                sectionDelays.get(evt.getAffectedSectionId())[0]++;
                sectionDelays.get(evt.getAffectedSectionId())[1] += evt.getDelayMinutes();
            }
        }

        List<BottleneckSection> bottlenecks = new ArrayList<>();
        for (Map.Entry<UUID, int[]> entry : sectionDelays.entrySet()) {
            int cnt = entry.getValue()[0];
            int mins = entry.getValue()[1];
            double index = Math.min(1.0, (mins / 30.0));
            bottlenecks.add(new BottleneckSection(entry.getKey(), "SEC-" + entry.getKey().toString().substring(0, 4), cnt, mins, index));
        }
        bottlenecks.sort(Comparator.comparing(BottleneckSection::totalDelayMinutesAccumulated).reversed());

        List<String> keyRecommendations = new ArrayList<>();
        if (otp.overallOtpPercentage() < 90.0) {
            keyRecommendations.add("Increase scheduled dwell buffers at high-traffic intermediate junctions by +2 minutes.");
        }
        if (!bottlenecks.isEmpty()) {
            keyRecommendations.add(String.format("Prioritize dynamic loop line bypass routing for critical bottleneck %s.", bottlenecks.get(0).sectionCode()));
        }
        if (adoption < 70.0) {
            keyRecommendations.add("Adjust AI confidence threshold in RAG engine to increase autonomous dispatch adoption.");
        }
        if (keyRecommendations.isEmpty()) {
            keyRecommendations.add("Operational performance optimal. No urgent infrastructure or dispatch adjustments required.");
        }

        return new PostMortemReport(
                simulationId,
                sim.getName(),
                otp,
                energy,
                autopilotCount,
                operatorCount,
                Math.round(adoption * 100.0) / 100.0,
                Math.max(0, (int) (otp.totalOperatedTrains() * 3.5)), // Delay recovered estimation
                bottlenecks.stream().limit(5).toList(),
                keyRecommendations
        );
    }

    public ScenarioComparisonResult compareScenarios(UUID baselineId, UUID comparisonId) {
        OTPMetrics baseOtp = otpAnalyticsService.calculateOTPMetrics(baselineId);
        OTPMetrics compOtp = otpAnalyticsService.calculateOTPMetrics(comparisonId);

        EnergyMetrics baseEnergy = energyAnalyticsService.calculateEnergyMetrics(baselineId);
        EnergyMetrics compEnergy = energyAnalyticsService.calculateEnergyMetrics(comparisonId);

        double otpDelta = Math.round((compOtp.overallOtpPercentage() - baseOtp.overallOtpPercentage()) * 100.0) / 100.0;
        double delayDelta = Math.round((compOtp.averageDelayMinutes() - baseOtp.averageDelayMinutes()) * 100.0) / 100.0;
        double energyDelta = Math.round((compEnergy.netEnergyKwh() - baseEnergy.netEnergyKwh()) * 100.0) / 100.0;

        String summary = String.format(
                "Comparison: OTP changed by %+.2f%% (from %.2f%% to %.2f%%). Average train delay changed by %+.2f minutes.",
                otpDelta, baseOtp.overallOtpPercentage(), compOtp.overallOtpPercentage(), delayDelta
        );

        return new ScenarioComparisonResult(
                baselineId,
                comparisonId,
                baseOtp,
                compOtp,
                otpDelta,
                delayDelta,
                baseEnergy,
                compEnergy,
                energyDelta,
                summary
        );
    }
}
