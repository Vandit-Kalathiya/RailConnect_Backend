package com.railconnect.simulation_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.simulation_service.controller.dto.InjectDelayRequest;
import com.railconnect.simulation_service.controller.dto.ManualHoldRequest;
import com.railconnect.simulation_service.controller.dto.ManualPlatformRequest;
import com.railconnect.simulation_service.controller.dto.ManualPriorityRequest;
import com.railconnect.simulation_service.controller.dto.ManualReleaseRequest;
import com.railconnect.simulation_service.dispatch.DispatchActionType;
import com.railconnect.simulation_service.dispatch.DispatchDecision;
import com.railconnect.simulation_service.dispatch.actions.AssignPlatformCommand;
import com.railconnect.simulation_service.dispatch.actions.ChangePriorityCommand;
import com.railconnect.simulation_service.dispatch.actions.CommandBus;
import com.railconnect.simulation_service.dispatch.actions.HoldTrainCommand;
import com.railconnect.simulation_service.dispatch.actions.InjectDelayCommand;
import com.railconnect.simulation_service.dispatch.actions.ReleaseTrainCommand;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DispatchDecisionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DispatchControllerTest {

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    private CommandBus commandBus;
    private DispatchDecisionRepository dispatchDecisionRepository;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        commandBus = Mockito.mock(CommandBus.class);
        dispatchDecisionRepository = Mockito.mock(DispatchDecisionRepository.class);

        DispatchController controller = new DispatchController(commandBus, dispatchDecisionRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/dispatch/hold dispatches HoldTrainCommand")
    void holdTrain() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID trainOpId = UUID.randomUUID();
        ManualHoldRequest request = new ManualHoldRequest(trainOpId, 300, "Signal Hold", "OPERATOR");

        mockMvc.perform(post("/api/v1/simulations/{id}/dispatch/hold", simId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(commandBus).dispatch(any(HoldTrainCommand.class));
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/dispatch/release dispatches ReleaseTrainCommand")
    void releaseTrain() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID trainOpId = UUID.randomUUID();
        ManualReleaseRequest request = new ManualReleaseRequest(trainOpId, "Clear signal", "OPERATOR");

        mockMvc.perform(post("/api/v1/simulations/{id}/dispatch/release", simId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(commandBus).dispatch(any(ReleaseTrainCommand.class));
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/dispatch/platform dispatches AssignPlatformCommand")
    void assignPlatform() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID trainOpId = UUID.randomUUID();
        UUID platId = UUID.randomUUID();
        ManualPlatformRequest request = new ManualPlatformRequest(trainOpId, platId, "Reassign", "OPERATOR");

        mockMvc.perform(post("/api/v1/simulations/{id}/dispatch/platform", simId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(commandBus).dispatch(any(AssignPlatformCommand.class));
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/dispatch/priority dispatches ChangePriorityCommand")
    void changePriority() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID trainOpId = UUID.randomUUID();
        ManualPriorityRequest request = new ManualPriorityRequest(trainOpId, 2, "Upgrade", "OPERATOR");

        mockMvc.perform(post("/api/v1/simulations/{id}/dispatch/priority", simId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(commandBus).dispatch(any(ChangePriorityCommand.class));
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/dispatch/delay dispatches InjectDelayCommand")
    void injectDelay() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID trainOpId = UUID.randomUUID();
        InjectDelayRequest request = new InjectDelayRequest(trainOpId, 15, "WEATHER", "OPERATOR");

        mockMvc.perform(post("/api/v1/simulations/{id}/dispatch/delay", simId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(commandBus).dispatch(any(InjectDelayCommand.class));
    }

    @Test
    @DisplayName("GET /api/v1/simulations/{id}/dispatch/decisions returns decision history")
    void getDecisions() throws Exception {
        UUID simId = UUID.randomUUID();
        DispatchDecision decision = DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(simId)
                .trainOperationId(UUID.randomUUID())
                .actionType(DispatchActionType.HOLD)
                .rationale("Test Hold")
                .actor("DISPATCHER")
                .build();

        when(dispatchDecisionRepository.findBySimulationIdOrderByCreatedAtDesc(simId))
                .thenReturn(List.of(decision));

        mockMvc.perform(get("/api/v1/simulations/{id}/dispatch/decisions", simId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].actionType").value("HOLD"))
                .andExpect(jsonPath("$[0].rationale").value("Test Hold"));
    }
}
