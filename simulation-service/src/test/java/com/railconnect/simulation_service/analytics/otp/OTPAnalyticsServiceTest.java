package com.railconnect.simulation_service.analytics.otp;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DelayEventRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.simulation.delay.DelayCause;
import com.railconnect.simulation_service.simulation.delay.DelayEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

class OTPAnalyticsServiceTest {

    private TrainOperationRepository trainOperationRepository;
    private DelayEventRepository delayEventRepository;
    private MasterCatalogService masterCatalogService;
    private OTPAnalyticsService otpAnalyticsService;

    @BeforeEach
    void setUp() {
        trainOperationRepository = Mockito.mock(TrainOperationRepository.class);
        delayEventRepository = Mockito.mock(DelayEventRepository.class);
        masterCatalogService = Mockito.mock(MasterCatalogService.class);
        otpAnalyticsService = new OTPAnalyticsService(trainOperationRepository, delayEventRepository, masterCatalogService);
    }

    @Test
    @DisplayName("Calculate OTP metrics correctly categorizes on-time, minor, and major delays")
    void calculateOTPMetrics() {
        UUID simId = UUID.randomUUID();

        TrainCatalogDto train1 = TrainCatalogDto.builder().id("train-1").trainType("RAJDHANI").build();
        TrainCatalogDto train2 = TrainCatalogDto.builder().id("train-2").trainType("PASSENGER").build();

        TrainOperation op1 = TrainOperation.builder().id(UUID.randomUUID()).trainId("train-1").trainType("RAJDHANI").simulationId(simId).delayMinutes(2).state(TrainLifecycleState.RUNNING).build(); // on-time
        TrainOperation op2 = TrainOperation.builder().id(UUID.randomUUID()).trainId("train-2").trainType("PASSENGER").simulationId(simId).delayMinutes(20).state(TrainLifecycleState.DELAYED).build(); // major delay

        when(trainOperationRepository.findBySimulationId(simId)).thenReturn(List.of(op1, op2));

        DelayEvent delay = DelayEvent.builder().simulationId(simId).cause(DelayCause.SIGNAL_DELAY).delayMinutes(20).build();
        when(delayEventRepository.findBySimulationId(simId)).thenReturn(List.of(delay));

        OTPMetrics metrics = otpAnalyticsService.calculateOTPMetrics(simId);

        assertNotNull(metrics);
        assertEquals(2, metrics.totalOperatedTrains());
        assertEquals(1, metrics.onTimeTrains());
        assertEquals(0, metrics.minorDelayedTrains());
        assertEquals(1, metrics.majorDelayedTrains());
        assertEquals(50.0, metrics.overallOtpPercentage());
        assertEquals(11.0, metrics.averageDelayMinutes());
        assertEquals(1, metrics.delayCauseBreakdown().size());
        assertEquals(DelayCause.SIGNAL_DELAY, metrics.delayCauseBreakdown().get(0).cause());
    }
}
