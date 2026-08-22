package com.railconnect.simulation_service.analytics.energy;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.CoachCatalogDto;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class EnergyAnalyticsServiceTest {

    private TrainOperationRepository trainOperationRepository;
    private MasterCatalogService masterCatalogService;
    private EnergyAnalyticsService energyAnalyticsService;

    @BeforeEach
    void setUp() {
        trainOperationRepository = Mockito.mock(TrainOperationRepository.class);
        masterCatalogService = Mockito.mock(MasterCatalogService.class);
        energyAnalyticsService = new EnergyAnalyticsService(trainOperationRepository, masterCatalogService);
    }

    @Test
    @DisplayName("Calculate energy metrics computes traction, regenerative braking, and SEC")
    void calculateEnergyMetrics() {
        UUID simId = UUID.randomUUID();
        UUID opId = UUID.randomUUID();

        TrainOperation op = TrainOperation.builder().id(opId).trainId("train-12951").simulationId(simId).build();
        when(trainOperationRepository.findBySimulationId(simId)).thenReturn(List.of(op));

        List<CoachCatalogDto> coaches = List.of(
                CoachCatalogDto.builder().id(UUID.randomUUID().toString()).travelClass("2A").build(),
                CoachCatalogDto.builder().id(UUID.randomUUID().toString()).travelClass("3A").build()
        );
        when(masterCatalogService.getTrainCoaches("train-12951")).thenReturn(coaches);

        EnergyMetrics metrics = energyAnalyticsService.calculateEnergyMetrics(simId);

        assertNotNull(metrics);
        assertEquals(1, metrics.totalTrainsEvaluated());
        assertTrue(metrics.totalTractionEnergyKwh() > 0.0);
        assertTrue(metrics.regeneratedEnergyKwh() > 0.0);
        assertEquals(20.0, metrics.energyEfficiencyPercentage()); // 20% regenerative recovery
        assertTrue(metrics.netEnergyKwh() < metrics.totalTractionEnergyKwh());
        assertTrue(metrics.co2SavedVsDieselKg() > 0.0);
    }
}
