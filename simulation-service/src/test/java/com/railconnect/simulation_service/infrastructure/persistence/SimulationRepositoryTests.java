package com.railconnect.simulation_service.infrastructure.persistence;

import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
@TestPropertySource(locations = "classpath:application-test.properties")
class SimulationRepositoryTests {

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private TrainOperationRepository trainOperationRepository;

    @Autowired
    private ScheduleStopRepository scheduleStopRepository;

    @Test
    @DisplayName("Persist and query operational simulation domain model hierarchy")
    void testPersistAndQueryDomainHierarchy() {
        // 1. Simulation Scenario
        Simulation simulation = simulationRepository.save(Simulation.builder()
                .id(UUID.randomUUID())
                .name("Western Railway Mainline Sim")
                .status(SimulationStatus.RUNNING)
                .clockMode(ClockMode.REAL_TIME)
                .speedFactor(1.0)
                .seed(12345L)
                .simulationTime(Instant.now())
                .build());

        assertNotNull(simulation.getId());

        // 2. Train Operation
        LocalDate journeyDate = LocalDate.of(2026, 9, 19);
        TrainOperation operation = trainOperationRepository.save(TrainOperation.builder()
                .id(UUID.randomUUID())
                .trainId("train-12951")
                .trainNumber("12951")
                .trainName("Mumbai Rajdhani Express")
                .trainType("RAJDHANI")
                .sourceStationCode("ADI")
                .destinationStationCode("MMCT")
                .currentStationCode("ADI")
                .currentPlatformNumber("1")
                .journeyDate(journeyDate)
                .simulationId(simulation.getId())
                .state(TrainLifecycleState.SCHEDULED)
                .currentPriority(1)
                .build());

        assertTrue(trainOperationRepository.existsByTrainIdAndJourneyDateAndSimulationId(
                "train-12951", journeyDate, simulation.getId()));

        List<TrainOperation> activeOps = trainOperationRepository.findActiveOperationsBySimulationId(simulation.getId());
        assertEquals(1, activeOps.size());

        // 3. Operational Schedule Stop
        ScheduleStop stop = scheduleStopRepository.save(ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(operation.getId())
                .stationCode("ADI")
                .stationName("Ahmedabad Junction")
                .platformNumber("1")
                .stopSequence(1)
                .scheduledArrival(Instant.now())
                .scheduledDeparture(Instant.now().plusSeconds(300))
                .isSource(true)
                .build());

        assertNotNull(stop.getId());
        List<ScheduleStop> stops = scheduleStopRepository.findByTrainOperationIdOrderByStopSequenceAsc(operation.getId());
        assertEquals(1, stops.size());
        assertEquals("ADI", stops.get(0).getStationCode());
    }
}
