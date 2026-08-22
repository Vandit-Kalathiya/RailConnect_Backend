package com.railconnect.simulation_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.simulation_service.ai.copilot.AIDispatchAdvisor;
import com.railconnect.simulation_service.ai.copilot.AIDispatchRecommendation;
import com.railconnect.simulation_service.ai.model.OperationalIncident;
import com.railconnect.simulation_service.ai.rag.DispatchRAGService;
import com.railconnect.simulation_service.ai.rag.HistoricalIncidentPrecedent;
import com.railconnect.simulation_service.ai.rag.QdrantVectorStoreService;
import com.railconnect.simulation_service.ai.routing.DecisionRouter;
import com.railconnect.simulation_service.ai.routing.RoutingDecision;
import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.controller.dto.EvaluateAutopilotRequest;
import com.railconnect.simulation_service.controller.dto.IndexIncidentRequest;
import com.railconnect.simulation_service.dispatch.DispatchActionType;
import com.railconnect.simulation_service.infrastructure.persistence.repository.OperationalIncidentRepository;
import com.railconnect.simulation_service.scheduling.conflict.ConflictType;
import com.railconnect.simulation_service.simulation.delay.DelayCause;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AICopilotControllerTest {

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    private QdrantVectorStoreService vectorStore;
    private OperationalIncidentRepository incidentRepository;
    private DispatchRAGService ragService;
    private AIDispatchAdvisor dispatchAdvisor;
    private DecisionRouter decisionRouter;
    private MasterCatalogService masterCatalogService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        vectorStore = Mockito.mock(QdrantVectorStoreService.class);
        incidentRepository = Mockito.mock(OperationalIncidentRepository.class);
        ragService = Mockito.mock(DispatchRAGService.class);
        dispatchAdvisor = Mockito.mock(AIDispatchAdvisor.class);
        decisionRouter = Mockito.mock(DecisionRouter.class);
        masterCatalogService = Mockito.mock(MasterCatalogService.class);

        AICopilotController controller = new AICopilotController(
                vectorStore, incidentRepository, ragService, dispatchAdvisor, decisionRouter, masterCatalogService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/ai/incidents/index stores and indexes incident")
    void indexIncident() throws Exception {
        UUID simId = UUID.randomUUID();
        IndexIncidentRequest request = new IndexIncidentRequest(
                "Track fault at ST approach", DelayCause.SIGNAL_DELAY, "BRC-ST", "ST", "Rerouted via Loop 2", 10, 0.95);

        OperationalIncident saved = OperationalIncident.builder()
                .id(UUID.randomUUID())
                .simulationId(simId)
                .summary(request.summary())
                .cause(request.cause())
                .resolutionApplied(request.resolutionApplied())
                .delayRecoveredMinutes(10)
                .effectivenessScore(0.95)
                .build();

        when(incidentRepository.save(any(OperationalIncident.class))).thenReturn(saved);

        mockMvc.perform(post("/api/v1/simulations/{simulationId}/ai/incidents/index", simId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary").value("Track fault at ST approach"));

        verify(vectorStore).indexIncident(any(OperationalIncident.class));
    }

    @Test
    @DisplayName("GET /api/v1/simulations/{id}/ai/incidents/similar returns RAG semantic precedents")
    void findSimilarIncidents() throws Exception {
        UUID simId = UUID.randomUUID();
        HistoricalIncidentPrecedent precedent = new HistoricalIncidentPrecedent(
                UUID.randomUUID(), "Signal failure at ADI", DelayCause.SIGNAL_DELAY, "Hold train", 8, 0.9, 0.88);

        when(ragService.searchByQuery(eq("signal failure"), anyInt()))
                .thenReturn(List.of(precedent));

        mockMvc.perform(get("/api/v1/simulations/{simulationId}/ai/incidents/similar", simId)
                        .param("query", "signal failure"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].summary").value("Signal failure at ADI"))
                .andExpect(jsonPath("$[0].similarityScore").value(0.88));
    }

    @Test
    @DisplayName("POST /api/v1/simulations/{id}/ai/autopilot/evaluate routes decision")
    void evaluateAutopilot() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID trainAId = UUID.randomUUID();
        UUID trainBId = UUID.randomUUID();

        TrainCatalogDto trainA = TrainCatalogDto.builder().id(trainAId.toString()).trainNumber("12951").trainType("RAJDHANI").build();
        TrainCatalogDto trainB = TrainCatalogDto.builder().id(trainBId.toString()).trainNumber("59049").trainType("PASSENGER").build();

        when(masterCatalogService.getTrainById(trainAId.toString())).thenReturn(trainA);
        when(masterCatalogService.getTrainById(trainBId.toString())).thenReturn(trainB);

        AIDispatchRecommendation rec = new AIDispatchRecommendation(
                UUID.randomUUID(), DispatchActionType.HOLD, trainBId, "59049", "Hold for passage", 0.92, List.of(), List.of(), 180, null);

        when(dispatchAdvisor.recommend(eq(simId), any())).thenReturn(rec);
        when(decisionRouter.routeAndExecute(eq(simId), eq(rec), any(), eq(4)))
                .thenReturn(RoutingDecision.autopilot(rec, "Low severity auto-executed"));

        EvaluateAutopilotRequest request = new EvaluateAutopilotRequest(
                trainAId, trainBId, ConflictType.TRACK_OVERLAP, "Track overlap", 4);

        mockMvc.perform(post("/api/v1/simulations/{simulationId}/ai/autopilot/evaluate", simId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autoExecuted").value(true))
                .andExpect(jsonPath("$.executionMode").value("AUTOPILOT"));
    }
}
