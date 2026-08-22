package com.railconnect.simulation_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.simulation_service.analytics.energy.EnergyAnalyticsService;
import com.railconnect.simulation_service.analytics.energy.EnergyMetrics;
import com.railconnect.simulation_service.analytics.otp.OTPAnalyticsService;
import com.railconnect.simulation_service.analytics.otp.OTPMetrics;
import com.railconnect.simulation_service.analytics.postmortem.PostMortemEngine;
import com.railconnect.simulation_service.analytics.postmortem.PostMortemReport;
import com.railconnect.simulation_service.analytics.postmortem.ScenarioComparisonResult;
import com.railconnect.simulation_service.controller.dto.CompareScenariosRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AnalyticsControllerTest {

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    private OTPAnalyticsService otpAnalyticsService;
    private EnergyAnalyticsService energyAnalyticsService;
    private PostMortemEngine postMortemEngine;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        otpAnalyticsService = Mockito.mock(OTPAnalyticsService.class);
        energyAnalyticsService = Mockito.mock(EnergyAnalyticsService.class);
        postMortemEngine = Mockito.mock(PostMortemEngine.class);

        AnalyticsController controller = new AnalyticsController(
                otpAnalyticsService, energyAnalyticsService, postMortemEngine);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("GET /api/v1/simulations/{id}/analytics/otp returns OTP and delay metrics")
    void getOTPMetrics() throws Exception {
        UUID simId = UUID.randomUUID();
        OTPMetrics otp = new OTPMetrics(simId, 10, 8, 2, 0, 0, 80.0, 4.5, Map.of(), List.of());
        when(otpAnalyticsService.calculateOTPMetrics(simId)).thenReturn(otp);

        mockMvc.perform(get("/api/v1/simulations/{id}/analytics/otp", simId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overallOtpPercentage").value(80.0))
                .andExpect(jsonPath("$.totalOperatedTrains").value(10));
    }

    @Test
    @DisplayName("GET /api/v1/simulations/{id}/analytics/energy returns energy metrics")
    void getEnergyMetrics() throws Exception {
        UUID simId = UUID.randomUUID();
        EnergyMetrics energy = new EnergyMetrics(simId, 10, 4000, 2000000, 37000, 7400, 29600, 14.8, 25160, 20.0);
        when(energyAnalyticsService.calculateEnergyMetrics(simId)).thenReturn(energy);

        mockMvc.perform(get("/api/v1/simulations/{id}/analytics/energy", simId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netEnergyKwh").value(29600.0))
                .andExpect(jsonPath("$.energyEfficiencyPercentage").value(20.0));
    }

    @Test
    @DisplayName("GET /api/v1/simulations/{id}/analytics/post-mortem returns full report")
    void getPostMortemReport() throws Exception {
        UUID simId = UUID.randomUUID();
        OTPMetrics otp = new OTPMetrics(simId, 10, 8, 2, 0, 0, 80.0, 4.5, Map.of(), List.of());
        EnergyMetrics energy = new EnergyMetrics(simId, 10, 4000, 2000000, 37000, 7400, 29600, 14.8, 25160, 20.0);

        PostMortemReport report = new PostMortemReport(
                simId, "Morning Sim", otp, energy, 5, 1, 83.33, 20, List.of(), List.of("Buffer dwells"));
        when(postMortemEngine.generateReport(simId)).thenReturn(report);

        mockMvc.perform(get("/api/v1/simulations/{id}/analytics/post-mortem", simId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulationName").value("Morning Sim"))
                .andExpect(jsonPath("$.totalAutopilotDecisions").value(5))
                .andExpect(jsonPath("$.autopilotAdoptionRate").value(83.33));
    }

    @Test
    @DisplayName("POST /api/v1/simulations/compare compares two simulation runs")
    void compareScenarios() throws Exception {
        UUID baseId = UUID.randomUUID();
        UUID compId = UUID.randomUUID();

        OTPMetrics baseOtp = new OTPMetrics(baseId, 10, 7, 2, 1, 0, 70.0, 8.0, Map.of(), List.of());
        OTPMetrics compOtp = new OTPMetrics(compId, 10, 9, 1, 0, 0, 90.0, 3.0, Map.of(), List.of());
        EnergyMetrics baseEnergy = new EnergyMetrics(baseId, 10, 4000, 2000000, 37000, 7400, 29600, 14.8, 25160, 20.0);
        EnergyMetrics compEnergy = new EnergyMetrics(compId, 10, 4000, 2000000, 36000, 7200, 28800, 14.4, 24480, 20.0);

        ScenarioComparisonResult comparison = new ScenarioComparisonResult(
                baseId, compId, baseOtp, compOtp, 20.0, -5.0, baseEnergy, compEnergy, -800.0, "Improved by +20%");

        when(postMortemEngine.compareScenarios(baseId, compId)).thenReturn(comparison);

        CompareScenariosRequest request = new CompareScenariosRequest(baseId, compId);

        mockMvc.perform(post("/api/v1/simulations/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otpDeltaPercentage").value(20.0))
                .andExpect(jsonPath("$.averageDelayDeltaMinutes").value(-5.0));
    }
}
