package com.railconnect.simulation_service.controller;

import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DelayEventRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.simulation.delay.DelayCause;
import com.railconnect.simulation_service.simulation.delay.DelayEvent;
import com.railconnect.simulation_service.simulation.delay.DelaySeverity;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
public class TrainOperationControllerTest {

    private MockMvc mockMvc;

    private TrainOperationRepository trainOperationRepository;
    private ScheduleStopRepository scheduleStopRepository;
    private DelayEventRepository delayEventRepository;
    private TrainRuntimeManager trainRuntimeManager;
    private com.railconnect.simulation_service.client.MasterCatalogService masterCatalogService;
    private com.railconnect.simulation_service.scheduling.timetable.TimetableCalculator timetableCalculator;
    private com.railconnect.simulation_service.scheduling.generator.TrainGenerationService trainGenerationService;
    private com.railconnect.simulation_service.simulation.clock.SimulationClock simulationClock;
    private com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository simulationRepository;

    @BeforeEach
    void setUp() {
        trainOperationRepository = Mockito.mock(TrainOperationRepository.class);
        scheduleStopRepository = Mockito.mock(ScheduleStopRepository.class);
        delayEventRepository = Mockito.mock(DelayEventRepository.class);
        trainRuntimeManager = Mockito.mock(TrainRuntimeManager.class);
        masterCatalogService = Mockito.mock(com.railconnect.simulation_service.client.MasterCatalogService.class);
        timetableCalculator = Mockito.mock(com.railconnect.simulation_service.scheduling.timetable.TimetableCalculator.class);
        trainGenerationService = Mockito.mock(com.railconnect.simulation_service.scheduling.generator.TrainGenerationService.class);
        simulationClock = Mockito.mock(com.railconnect.simulation_service.simulation.clock.SimulationClock.class);
        simulationRepository = Mockito.mock(com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository.class);

        TrainOperationController controller = new TrainOperationController(
                trainOperationRepository,
                scheduleStopRepository,
                delayEventRepository,
                trainRuntimeManager,
                masterCatalogService,
                timetableCalculator,
                trainGenerationService,
                simulationClock,
                simulationRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("GET /api/v1/simulations/{id}/trains returns train operation list")
    void listTrains() throws Exception {
        UUID simId = UUID.randomUUID();
        TrainOperation op = TrainOperation.builder()
                .id(UUID.randomUUID())
                .trainId("train-12951")
                .trainNumber("12951")
                .journeyDate(LocalDate.of(2026, 9, 19))
                .simulationId(simId)
                .state(TrainLifecycleState.RUNNING)
                .build();

        when(trainOperationRepository.findBySimulationId(simId)).thenReturn(List.of(op));

        mockMvc.perform(get("/api/v1/simulations/{simulationId}/trains", simId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trainNumber").value("12951"))
                .andExpect(jsonPath("$[0].state").value("RUNNING"));
    }

    @Test
    @DisplayName("GET /api/v1/simulations/{id}/trains/{opId} returns live runtime state")
    void getLiveTrain() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID opId = UUID.randomUUID();

        TrainRuntimeState state = TrainRuntimeState.builder()
                .trainOperationId(opId)
                .trainNumber("12951")
                .state(TrainLifecycleState.RUNNING)
                .currentSpeedKmh(110.0)
                .percentThroughSection(0.45)
                .latitude(22.5)
                .longitude(73.0)
                .build();

        when(trainRuntimeManager.get(opId)).thenReturn(state);

        mockMvc.perform(get("/api/v1/simulations/{simulationId}/trains/{operationId}", simId, opId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainNumber").value("12951"))
                .andExpect(jsonPath("$.currentSpeedKmh").value(110.0))
                .andExpect(jsonPath("$.percentThroughSection").value(0.45));
    }

    @Test
    @DisplayName("GET /api/v1/simulations/{id}/trains/{opId}/stops returns ordered stops")
    void getStops() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID opId = UUID.randomUUID();

        ScheduleStop stop1 = ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(opId)
                .stationId(UUID.randomUUID())
                .stopSequence(1)
                .isSource(true)
                .build();

        when(scheduleStopRepository.findByTrainOperationIdOrderByStopSequenceAsc(opId))
                .thenReturn(List.of(stop1));

        mockMvc.perform(get("/api/v1/simulations/{simulationId}/trains/{operationId}/stops", simId, opId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].stopSequence").value(1))
                .andExpect(jsonPath("$[0].source").value(true));
    }

    @Test
    @DisplayName("GET /api/v1/simulations/{id}/trains/{opId}/delays returns delay event history")
    void getDelays() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID opId = UUID.randomUUID();

        DelayEvent delay = DelayEvent.builder()
                .id(UUID.randomUUID())
                .simulationId(simId)
                .trainOperationId(opId)
                .cause(DelayCause.SIGNAL_DELAY)
                .delayMinutes(7)
                .severity(DelaySeverity.MEDIUM)
                .startTime(Instant.now())
                .build();

        when(delayEventRepository.findByTrainOperationIdOrderByStartTimeAsc(opId))
                .thenReturn(List.of(delay));

        mockMvc.perform(get("/api/v1/simulations/{simulationId}/trains/{operationId}/delays", simId, opId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cause").value("SIGNAL_DELAY"))
                .andExpect(jsonPath("$[0].delayMinutes").value(7));
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/trains/schedule schedules a train into the simulation")
    void scheduleTrain() throws Exception {
        UUID simId = UUID.randomUUID();
        com.railconnect.simulation_service.domain.simulation.Simulation sim = com.railconnect.simulation_service.domain.simulation.Simulation.builder()
                .id(simId)
                .name("Test Sim")
                .status(com.railconnect.simulation_service.domain.simulation.SimulationStatus.RUNNING)
                .build();
        // ensureSimulationExists guards on existsById, not findById: that is the only lookup this
        // endpoint performs, so it is the only one stubbed here.
        when(simulationRepository.existsById(simId)).thenReturn(true);

        com.railconnect.simulation_service.client.dto.TrainCatalogDto catalogDto = com.railconnect.simulation_service.client.dto.TrainCatalogDto.builder()
                .id("train-20901")
                .trainNumber("20901")
                .trainName("Vande Bharat Express")
                .trainType("VANDE_BHARAT")
                .sourceStationCode("MMCT")
                .destinationStationCode("GIMB")
                .schedules(List.of(
                        com.railconnect.simulation_service.client.dto.ScheduleCatalogDto.builder()
                                .stationCode("MMCT").stopNumber(1).departureTime("06:00").distanceKm(0).dayNumber(1).build(),
                        com.railconnect.simulation_service.client.dto.ScheduleCatalogDto.builder()
                                .stationCode("GIMB").stopNumber(2).arrivalTime("14:00").distanceKm(650).dayNumber(1).build()
                ))
                .build();

        when(masterCatalogService.getTrainByNumber("20901")).thenReturn(catalogDto);

        com.railconnect.simulation_service.scheduling.timetable.Timetable timetable = new com.railconnect.simulation_service.scheduling.timetable.Timetable(
                List.of(
                        ScheduleStop.builder().stationCode("MMCT").stopSequence(1).isSource(true).scheduledDeparture(Instant.parse("2026-10-23T06:00:00Z")).build(),
                        ScheduleStop.builder().stationCode("GIMB").stopSequence(2).isDestination(true).scheduledArrival(Instant.parse("2026-10-23T14:00:00Z")).build()
                )
        );
        when(timetableCalculator.calculateFromCatalogSchedules(Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(timetable);
        when(trainOperationRepository.saveAndFlush(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));

        String requestJson = """
                {
                    "trainNumber": "20901",
                    "journeyDate": "2026-10-23",
                    "priority": 1,
                    "autoStartIfPast": false
                }
                """;

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/simulations/{simulationId}/trains/schedule", simId)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trainNumber").value("20901"))
                .andExpect(jsonPath("$.currentPriority").value(1));
    }

    @Test
    @DisplayName("DELETE /api/v1/simulations/{id}/trains/{opId} unregisters and removes the train")
    void removeTrain() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID opId = UUID.randomUUID();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/simulations/{simulationId}/trains/{operationId}", simId, opId))
                .andExpect(status().isNoContent());

        Mockito.verify(trainRuntimeManager).unregister(opId);
        Mockito.verify(trainOperationRepository).deleteById(opId);
    }
}

