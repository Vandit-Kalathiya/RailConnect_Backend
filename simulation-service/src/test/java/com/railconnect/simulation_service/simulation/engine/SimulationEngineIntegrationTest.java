package com.railconnect.simulation_service.simulation.engine;

import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.simulation.clock.SimulationClock;
import com.railconnect.simulation_service.simulation.occupancy.TrackManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
@TestPropertySource(locations = "classpath:application-test.properties")
class SimulationEngineIntegrationTest {

    @Autowired
    private SimulationEngine simulationEngine;

    @Autowired
    private SimulationClock simulationClock;

    @Autowired
    private TrainRuntimeManager trainRuntimeManager;

    @Autowired
    private TrackManager trackManager;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private TrainOperationRepository trainOperationRepository;

    @Autowired
    private ScheduleStopRepository scheduleStopRepository;

    private Simulation simulation;
    private TrainOperation operation;
    private Instant baseTime;

    @BeforeEach
    void setUp() {
        baseTime = Instant.parse("2026-09-19T06:00:00Z");

        simulation = simulationRepository.save(Simulation.builder()
                .id(UUID.randomUUID())
                .name("Realtime Tick Sim")
                .status(SimulationStatus.CREATED)
                .clockMode(ClockMode.REAL_TIME)
                .speedFactor(1.0)
                .seed(101L)
                .build());

        operation = trainOperationRepository.save(TrainOperation.builder()
                .id(UUID.randomUUID())
                .trainId("train-12951")
                .trainNumber("12951")
                .trainName("Mumbai Rajdhani")
                .trainType("RAJDHANI")
                .sourceStationCode("ADI")
                .destinationStationCode("ST")
                .currentStationCode("ADI")
                .journeyDate(LocalDate.of(2026, 9, 19))
                .simulationId(simulation.getId())
                .state(TrainLifecycleState.SCHEDULED)
                .scheduledDepartureTime(baseTime)
                .scheduledArrivalTime(baseTime.plus(Duration.ofMinutes(30)))
                .build());

        // Schedule Stops: ADI -> BRC -> ST
        scheduleStopRepository.save(ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(operation.getId())
                .stationCode("ADI")
                .stationName("Ahmedabad Junction")
                .stopSequence(1)
                .scheduledDeparture(baseTime)
                .isSource(true)
                .build());

        scheduleStopRepository.save(ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(operation.getId())
                .stationCode("BRC")
                .stationName("Vadodara Junction")
                .stopSequence(2)
                .scheduledArrival(baseTime.plus(Duration.ofMinutes(10)))
                .scheduledDeparture(baseTime.plus(Duration.ofMinutes(11)))
                .dwellDurationSeconds(60)
                .build());

        scheduleStopRepository.save(ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(operation.getId())
                .stationCode("ST")
                .stationName("Surat")
                .stopSequence(3)
                .scheduledArrival(baseTime.plus(Duration.ofMinutes(25)))
                .isDestination(true)
                .build());
    }

    @Test
    @DisplayName("Simulation engine executes lifecycle progression across ticks and stations")
    void testSimulationLifecycleProgression() {
        // Start simulation
        simulationEngine.startSimulation(simulation.getId(), baseTime, 1.0);
        assertTrue(simulationEngine.isRunning());

        TrainRuntimeState state = trainRuntimeManager.get(operation.getId());
        assertNotNull(state);
        assertEquals(TrainLifecycleState.SCHEDULED, state.getState());

        // Tick 1: Departure time reached -> Train becomes RUNNING
        simulationEngine.tick();
        assertEquals(TrainLifecycleState.RUNNING, state.getState());

        // Advance time to arrive at station BRC
        state.setPercentThroughSection(1.0);
        simulationClock.advance(Duration.ofMinutes(10));
        simulationEngine.tick();

        // Arrived and dwelling at BRC
        assertEquals(TrainLifecycleState.DWELLING, state.getState());
        assertNotNull(state.getCurrentPlatformId());

        // Advance time past dwell
        simulationClock.advance(Duration.ofSeconds(65));
        simulationEngine.tick();

        // Departed BRC and running
        assertEquals(TrainLifecycleState.RUNNING, state.getState());

        // Arrive at destination ST
        state.setPercentThroughSection(1.0);
        simulationClock.advance(Duration.ofMinutes(15));
        simulationEngine.tick();

        // Completed journey
        assertEquals(TrainLifecycleState.COMPLETED, state.getState());

        // Pause and stop
        simulationEngine.pauseSimulation();
        assertTrue(simulationClock.isPaused());

        simulationEngine.resumeSimulation();
        assertFalse(simulationClock.isPaused());

        simulationEngine.stopSimulation();
        assertFalse(simulationEngine.isRunning());
    }
}
