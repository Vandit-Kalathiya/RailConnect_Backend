package com.railconnect.simulation_service.analytics.postmortem;

import com.railconnect.simulation_service.analytics.energy.EnergyAnalyticsService;
import com.railconnect.simulation_service.analytics.energy.EnergyMetrics;
import com.railconnect.simulation_service.analytics.otp.OTPAnalyticsService;
import com.railconnect.simulation_service.analytics.otp.OTPMetrics;
import com.railconnect.simulation_service.dispatch.DispatchDecision;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DelayEventRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DispatchDecisionRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.simulation.delay.DelayEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class PostMortemEngineTest {

    private SimulationRepository simulationRepository;
    private OTPAnalyticsService otpAnalyticsService;
    private EnergyAnalyticsService energyAnalyticsService;
    private DispatchDecisionRepository dispatchDecisionRepository;
    private DelayEventRepository delayEventRepository;
    private PostMortemEngine postMortemEngine;

    @BeforeEach
    void setUp() {
        simulationRepository = Mockito.mock(SimulationRepository.class);
        otpAnalyticsService = Mockito.mock(OTPAnalyticsService.class);
        energyAnalyticsService = Mockito.mock(EnergyAnalyticsService.class);
        dispatchDecisionRepository = Mockito.mock(DispatchDecisionRepository.class);
        delayEventRepository = Mockito.mock(DelayEventRepository.class);

        postMortemEngine = new PostMortemEngine(
                simulationRepository, otpAnalyticsService, energyAnalyticsService,
                dispatchDecisionRepository, delayEventRepository);
    }

    @Test
    @DisplayName("Generate post-mortem report aggregates decisions, bottlenecks, and recommendations")
    void generateReport() {
        UUID simId = UUID.randomUUID();
        Simulation sim = Simulation.builder().id(simId).name("Rush Hour").status(SimulationStatus.COMPLETED).build();
        when(simulationRepository.findById(simId)).thenReturn(Optional.of(sim));

        OTPMetrics otp = new OTPMetrics(simId, 10, 8, 2, 0, 0, 80.0, 4.5, Map.of(), List.of());
        when(otpAnalyticsService.calculateOTPMetrics(simId)).thenReturn(otp);

        EnergyMetrics energy = new EnergyMetrics(simId, 10, 4000, 2000000, 37000, 7400, 29600, 14.8, 25160, 20.0);
        when(energyAnalyticsService.calculateEnergyMetrics(simId)).thenReturn(energy);

        List<DispatchDecision> decisions = List.of(
                DispatchDecision.builder().simulationId(simId).actor("AUTOPILOT").build(),
                DispatchDecision.builder().simulationId(simId).actor("AUTOPILOT").build(),
                DispatchDecision.builder().simulationId(simId).actor("OPERATOR").build()
        );
        when(dispatchDecisionRepository.findBySimulationIdOrderByCreatedAtDesc(simId)).thenReturn(decisions);

        UUID secId = UUID.randomUUID();
        DelayEvent delay = DelayEvent.builder().simulationId(simId).affectedSectionId(secId).delayMinutes(15).build();
        when(delayEventRepository.findBySimulationId(simId)).thenReturn(List.of(delay));

        PostMortemReport report = postMortemEngine.generateReport(simId);

        assertNotNull(report);
        assertEquals("Rush Hour", report.simulationName());
        assertEquals(2, report.totalAutopilotDecisions());
        assertEquals(1, report.totalOperatorOverrides());
        assertEquals(66.67, report.autopilotAdoptionRate());
        assertFalse(report.topBottlenecks().isEmpty());
        assertEquals(secId, report.topBottlenecks().get(0).sectionId());
        assertFalse(report.keyRecommendations().isEmpty());
    }

    @Test
    @DisplayName("Compare scenarios calculates delta in punctuality, delay, and energy")
    void compareScenarios() {
        UUID baseId = UUID.randomUUID();
        UUID compId = UUID.randomUUID();

        OTPMetrics baseOtp = new OTPMetrics(baseId, 10, 7, 2, 1, 0, 70.0, 8.0, Map.of(), List.of());
        OTPMetrics compOtp = new OTPMetrics(compId, 10, 9, 1, 0, 0, 90.0, 3.0, Map.of(), List.of());
        when(otpAnalyticsService.calculateOTPMetrics(baseId)).thenReturn(baseOtp);
        when(otpAnalyticsService.calculateOTPMetrics(compId)).thenReturn(compOtp);

        EnergyMetrics baseEnergy = new EnergyMetrics(baseId, 10, 4000, 2000000, 37000, 7400, 29600, 14.8, 25160, 20.0);
        EnergyMetrics compEnergy = new EnergyMetrics(compId, 10, 4000, 2000000, 36000, 7200, 28800, 14.4, 24480, 20.0);
        when(energyAnalyticsService.calculateEnergyMetrics(baseId)).thenReturn(baseEnergy);
        when(energyAnalyticsService.calculateEnergyMetrics(compId)).thenReturn(compEnergy);

        ScenarioComparisonResult result = postMortemEngine.compareScenarios(baseId, compId);

        assertNotNull(result);
        assertEquals(20.0, result.otpDeltaPercentage()); // +20% improvement
        assertEquals(-5.0, result.averageDelayDeltaMinutes()); // 5 min delay saved
        assertTrue(result.executiveSummary().contains("OTP changed by +20.00%"));
    }
}
