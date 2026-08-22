package com.railconnect.simulation_service.scheduling.generator;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.ScheduleCatalogDto;
import com.railconnect.simulation_service.client.dto.StationCatalogDto;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.GenerationRunRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.scheduling.run.GenerationRun;
import com.railconnect.simulation_service.scheduling.run.GenerationRunStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
@TestPropertySource(locations = "classpath:application-test.properties")
class TrainGenerationServiceIntegrationTest {

    @Autowired
    private TrainGenerationService trainGenerationService;

    @MockitoBean
    private MasterCatalogService masterCatalogService;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private TrainOperationRepository trainOperationRepository;

    @Autowired
    private ScheduleStopRepository scheduleStopRepository;

    @Autowired
    private GenerationRunRepository generationRunRepository;

    private Simulation simulation;

    @BeforeEach
    void setUp() {
        simulation = simulationRepository.save(Simulation.builder()
                .id(UUID.randomUUID())
                .name("Rolling Sim")
                .status(SimulationStatus.RUNNING)
                .clockMode(ClockMode.REAL_TIME)
                .speedFactor(1.0)
                .seed(42L)
                .simulationTime(Instant.now())
                .build());

        StationCatalogDto stationAdi = StationCatalogDto.builder().id("stn-adi").code("ADI").name("Ahmedabad Junction").city("Ahmedabad").build();
        StationCatalogDto stationBrc = StationCatalogDto.builder().id("stn-brc").code("BRC").name("Vadodara Junction").city("Vadodara").build();
        StationCatalogDto stationSt = StationCatalogDto.builder().id("stn-st").code("ST").name("Surat").city("Surat").build();

        ScheduleCatalogDto sch1 = ScheduleCatalogDto.builder().stationCode("ADI").stopNumber(1).arrivalTime("06:00").departureTime("06:00").distanceKm(0).build();
        ScheduleCatalogDto sch2 = ScheduleCatalogDto.builder().stationCode("BRC").stopNumber(2).arrivalTime("07:30").departureTime("07:35").distanceKm(100).build();
        ScheduleCatalogDto sch3 = ScheduleCatalogDto.builder().stationCode("ST").stopNumber(3).arrivalTime("09:15").departureTime("09:15").distanceKm(230).build();

        TrainCatalogDto train = TrainCatalogDto.builder()
                .id("train-12951")
                .trainNumber("12951")
                .trainName("Mumbai Rajdhani")
                .trainType("RAJDHANI")
                .sourceStationCode("ADI")
                .destinationStationCode("ST")
                .runsOnDays("MON,TUE,WED,THU,FRI,SAT,SUN")
                .active(true)
                .schedules(List.of(sch1, sch2, sch3))
                .build();

        when(masterCatalogService.getAllStations()).thenReturn(List.of(stationAdi, stationBrc, stationSt));
        when(masterCatalogService.getAllTrains()).thenReturn(List.of(train));
    }

    @Test
    @DisplayName("End-to-end rolling generation creates operations and timetables")
    void testEndToEndRollingGeneration() {
        int horizonDays = 3;
        long seed = 42L;

        GenerationRun run = trainGenerationService.runGeneration(simulation.getId(), horizonDays, GenerationMode.ON, seed);

        assertNotNull(run);
        assertEquals(GenerationRunStatus.COMPLETED, run.getStatus());
        assertEquals(3, run.getGeneratedCount());
        assertEquals(0, run.getSkippedCount());
        assertEquals(0, run.getFailedCount());

        List<TrainOperation> operations = trainOperationRepository.findBySimulationId(simulation.getId());
        assertEquals(3, operations.size());

        TrainOperation op1 = operations.get(0);
        List<ScheduleStop> stops = scheduleStopRepository.findByTrainOperationIdOrderByStopSequenceAsc(op1.getId());
        assertEquals(3, stops.size());
    }

    @Test
    @DisplayName("Idempotent generation skips already generated operations on subsequent runs")
    void testIdempotentGenerationSkipsExisting() {
        int horizonDays = 3;
        long seed = 42L;

        // Run 1: Generates 3 operations
        GenerationRun run1 = trainGenerationService.runGeneration(simulation.getId(), horizonDays, GenerationMode.ON, seed);
        assertEquals(3, run1.getGeneratedCount());
        assertEquals(0, run1.getSkippedCount());

        // Run 2: Same horizon, must skip all 3
        GenerationRun run2 = trainGenerationService.runGeneration(simulation.getId(), horizonDays, GenerationMode.ON, seed);
        assertEquals(0, run2.getGeneratedCount());
        assertEquals(3, run2.getSkippedCount());
        assertEquals(0, run2.getFailedCount());

        // Total persisted operations remains 3
        assertEquals(3, trainOperationRepository.findBySimulationId(simulation.getId()).size());
    }

    @Test
    @DisplayName("DRY_RUN mode computes counts without saving train operations")
    void testDryRunModeDoesNotPersist() {
        int horizonDays = 2;
        long seed = 42L;

        GenerationRun dryRun = trainGenerationService.runGeneration(simulation.getId(), horizonDays, GenerationMode.DRY_RUN, seed);

        assertEquals(2, dryRun.getGeneratedCount());
        assertEquals(0, dryRun.getSkippedCount());
        assertEquals(0, dryRun.getFailedCount());

        // No rows in database
        assertEquals(0, trainOperationRepository.findBySimulationId(simulation.getId()).size());
    }
}
