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

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TrainOperationControllerTest {

    private MockMvc mockMvc;

    private TrainOperationRepository trainOperationRepository;
    private ScheduleStopRepository scheduleStopRepository;
    private DelayEventRepository delayEventRepository;
    private TrainRuntimeManager trainRuntimeManager;

    @BeforeEach
    void setUp() {
        trainOperationRepository = Mockito.mock(TrainOperationRepository.class);
        scheduleStopRepository = Mockito.mock(ScheduleStopRepository.class);
        delayEventRepository = Mockito.mock(DelayEventRepository.class);
        trainRuntimeManager = Mockito.mock(TrainRuntimeManager.class);

        TrainOperationController controller = new TrainOperationController(
                trainOperationRepository, scheduleStopRepository, delayEventRepository, trainRuntimeManager);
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
}
