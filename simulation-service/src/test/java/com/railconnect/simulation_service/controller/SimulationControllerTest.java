package com.railconnect.simulation_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.simulation_service.controller.dto.CreateSimulationRequest;
import com.railconnect.simulation_service.controller.dto.GenerateTrainsRequest;
import com.railconnect.simulation_service.controller.dto.SetSpeedRequest;
import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import com.railconnect.simulation_service.scheduling.generator.GenerationMode;
import com.railconnect.simulation_service.scheduling.generator.TrainGenerationService;
import com.railconnect.simulation_service.scheduling.run.GenerationRun;
import com.railconnect.simulation_service.simulation.clock.SimulationClock;
import com.railconnect.simulation_service.simulation.engine.SimulationEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SimulationControllerTest {

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    private SimulationRepository simulationRepository;
    private SimulationEngine simulationEngine;
    private SimulationClock simulationClock;
    private TrainGenerationService trainGenerationService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        simulationRepository = Mockito.mock(SimulationRepository.class);
        simulationEngine = Mockito.mock(SimulationEngine.class);
        simulationClock = Mockito.mock(SimulationClock.class);
        trainGenerationService = Mockito.mock(TrainGenerationService.class);

        SimulationController controller = new SimulationController(
                simulationRepository, simulationEngine, simulationClock, trainGenerationService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("POST /api/v1/simulations creates new simulation record")
    void createSimulation() throws Exception {
        CreateSimulationRequest request = new CreateSimulationRequest("Morning Rush", ClockMode.REAL_TIME, 1.0, 123L);

        Simulation saved = Simulation.builder()
                .id(UUID.randomUUID())
                .name("Morning Rush")
                .status(SimulationStatus.CREATED)
                .clockMode(ClockMode.REAL_TIME)
                .speedFactor(1.0)
                .seed(123L)
                .build();

        when(simulationRepository.save(any(Simulation.class))).thenReturn(saved);

        mockMvc.perform(post("/api/v1/simulations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Morning Rush"))
                .andExpect(jsonPath("$.status").value("CREATED"));
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/start starts the simulation engine")
    void startSimulation() throws Exception {
        UUID simId = UUID.randomUUID();
        Simulation sim = Simulation.builder()
                .id(simId)
                .name("Running Sim")
                .status(SimulationStatus.RUNNING)
                .speedFactor(1.0)
                .build();

        when(simulationRepository.findById(simId)).thenReturn(Optional.of(sim));

        mockMvc.perform(post("/api/v1/simulations/{id}/start", simId)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RUNNING"));

        verify(simulationEngine).startSimulation(eq(simId), any(), eq(1.0));
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/speed updates simulation speed")
    void setSpeed() throws Exception {
        UUID simId = UUID.randomUUID();
        SetSpeedRequest request = new SetSpeedRequest(5.0);

        Simulation sim = Simulation.builder().id(simId).speedFactor(5.0).build();
        when(simulationRepository.findById(simId)).thenReturn(Optional.of(sim));

        mockMvc.perform(post("/api/v1/simulations/{id}/speed", simId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(simulationEngine).setSpeed(5.0);
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/generate triggers train generation run")
    void generateTrains() throws Exception {
        UUID simId = UUID.randomUUID();
        GenerateTrainsRequest request = new GenerateTrainsRequest(7, GenerationMode.ON, 42L);

        GenerationRun run = GenerationRun.start(simId, GenerationMode.ON, 42L);
        run.complete("Finished");

        when(simulationRepository.existsById(simId)).thenReturn(true);
        when(trainGenerationService.runGeneration(eq(simId), eq(7), eq(GenerationMode.ON), eq(42L)))
                .thenReturn(run);

        mockMvc.perform(post("/api/v1/simulations/{id}/generate", simId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }
}
