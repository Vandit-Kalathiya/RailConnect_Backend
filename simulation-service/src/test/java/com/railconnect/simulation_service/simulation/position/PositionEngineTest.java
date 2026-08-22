package com.railconnect.simulation_service.simulation.position;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PositionEngineTest {

    private MasterCatalogService masterCatalogService;
    private PositionEngine positionEngine;
    private UUID sectionId;

    @BeforeEach
    void setUp() {
        masterCatalogService = Mockito.mock(MasterCatalogService.class);
        positionEngine = new PositionEngine(masterCatalogService);
        sectionId = UUID.randomUUID();
    }

    @Test
    @DisplayName("Speed profile calculates acceleration, cruising, and deceleration phases")
    void speedProfileCalculations() {
        SpeedProfile profile = new SpeedProfile(120.0);

        // Acceleration zone (0% to 15%)
        assertTrue(profile.speedAt(0.05) < 120.0);

        // Cruising zone (15% to 85%)
        assertEquals(120.0, profile.speedAt(0.50), 0.001);

        // Deceleration zone (85% to 100%)
        assertTrue(profile.speedAt(0.95) < 120.0);
    }

    @Test
    @DisplayName("Position engine advances distance and interpolates GPS coordinates")
    void advancePositionAndCoordinates() {
        Instant t0 = Instant.parse("2026-09-19T06:00:00Z");
        Instant t1 = t0.plusSeconds(300); // 5 minutes

        TrainRuntimeState state = TrainRuntimeState.builder()
                .trainOperationId(UUID.randomUUID())
                .trainNumber("12951")
                .state(TrainLifecycleState.RUNNING)
                .currentSectionId(sectionId)
                .percentThroughSection(0.0)
                .currentSpeedKmh(0.0)
                .latitude(23.0225)
                .longitude(72.5714)
                .lastTickTime(t0)
                .build();

        positionEngine.advance(state, t1);

        assertTrue(state.getPercentThroughSection() > 0.0);
        assertTrue(state.getCurrentSpeedKmh() > 0.0);
        assertFalse(positionEngine.hasArrivedAtNextStation(state));

        // Advance further to > 90%
        state.setPercentThroughSection(0.92);
        positionEngine.advance(state, t1.plusSeconds(10));
        assertEquals(TrainLifecycleState.APPROACHING_STATION, state.getState());

        // Arrive at station
        state.setPercentThroughSection(1.0);
        assertTrue(positionEngine.hasArrivedAtNextStation(state));
    }
}
