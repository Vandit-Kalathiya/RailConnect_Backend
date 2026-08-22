package com.railconnect.simulation_service.passenger.display;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.StationCatalogDto;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.simulation.clock.SimulationClock;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

class StationDisplayBoardServiceTest {

    private MasterCatalogService masterCatalogService;
    private ScheduleStopRepository scheduleStopRepository;
    private TrainOperationRepository trainOperationRepository;
    private TrainRuntimeManager trainRuntimeManager;
    private SimulationClock simulationClock;
    private StationDisplayBoardService displayBoardService;

    @BeforeEach
    void setUp() {
        masterCatalogService = Mockito.mock(MasterCatalogService.class);
        scheduleStopRepository = Mockito.mock(ScheduleStopRepository.class);
        trainOperationRepository = Mockito.mock(TrainOperationRepository.class);
        trainRuntimeManager = Mockito.mock(TrainRuntimeManager.class);
        simulationClock = Mockito.mock(SimulationClock.class);

        displayBoardService = new StationDisplayBoardService(
                masterCatalogService, scheduleStopRepository,
                trainOperationRepository, trainRuntimeManager, simulationClock);
    }

    @Test
    @DisplayName("Display board aggregates scheduled and estimated arrival and departures with platform info")
    void getDisplayBoard() {
        StationCatalogDto station = StationCatalogDto.builder().id(UUID.randomUUID().toString()).code("BRC").name("Vadodara Junction").build();
        when(masterCatalogService.getStationByCode("BRC")).thenReturn(station);

        UUID opId = UUID.randomUUID();
        TrainCatalogDto train = TrainCatalogDto.builder().id("train-12951").trainNumber("12951").trainName("Mumbai Rajdhani").trainType("RAJDHANI").build();
        TrainOperation op = TrainOperation.builder().id(opId).trainId("train-12951").trainNumber("12951").journeyDate(LocalDate.now()).state(TrainLifecycleState.RUNNING).delayMinutes(10).build();

        Instant schedArr = Instant.parse("2026-09-19T10:00:00Z");
        Instant schedDep = Instant.parse("2026-09-19T10:10:00Z");

        ScheduleStop stop = ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(opId)
                .stationCode("BRC")
                .stationName("Vadodara Junction")
                .platformNumber("2")
                .stopSequence(2)
                .scheduledArrival(schedArr)
                .scheduledDeparture(schedDep)
                .isSource(false)
                .isDestination(false)
                .build();

        when(scheduleStopRepository.findByStationCode("BRC")).thenReturn(List.of(stop));
        when(trainOperationRepository.findById(opId)).thenReturn(Optional.of(op));
        when(masterCatalogService.getTrainByNumber("12951")).thenReturn(train);
        when(simulationClock.getSimulationTime()).thenReturn(Instant.parse("2026-09-19T09:45:00Z"));

        StationDisplayBoard board = displayBoardService.getDisplayBoard("BRC");

        assertNotNull(board);
        assertEquals("BRC", board.stationCode());
        assertFalse(board.arrivals().isEmpty());
        assertFalse(board.departures().isEmpty());

        StationBoardItem arrItem = board.arrivals().get(0);
        assertEquals("12951", arrItem.trainNumber());
        assertEquals("2", arrItem.platformNumber());
        assertEquals(10, arrItem.delayMinutes());
        assertEquals(Instant.parse("2026-09-19T10:10:00Z"), arrItem.estimatedTime()); // 10 min delay applied
    }
}
