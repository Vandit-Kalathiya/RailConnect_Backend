package com.railconnect.simulation_service.controller;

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
import com.railconnect.simulation_service.infrastructure.persistence.repository.OperationalIncidentRepository;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.simulation_service.scheduling.conflict.ConflictType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/simulations/{simulationId}/ai")
@RequiredArgsConstructor
@RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_DISPATCHER, SecurityConstants.ROLE_ANALYST})
public class AICopilotController {

    private final QdrantVectorStoreService vectorStore;
    private final OperationalIncidentRepository incidentRepository;
    private final DispatchRAGService ragService;
    private final AIDispatchAdvisor dispatchAdvisor;
    private final DecisionRouter decisionRouter;
    private final MasterCatalogService masterCatalogService;

    @PostMapping("/incidents/index")
    public ResponseEntity<OperationalIncident> indexIncident(
            @PathVariable UUID simulationId,
            @Valid @RequestBody IndexIncidentRequest request) {
        OperationalIncident incident = OperationalIncident.builder()
                .id(UUID.randomUUID())
                .simulationId(simulationId)
                .summary(request.summary())
                .cause(request.cause())
                .sectionCode(request.sectionCode())
                .stationCode(request.stationCode())
                .resolutionApplied(request.resolutionApplied())
                .delayRecoveredMinutes(request.delayRecoveredMinutes())
                .effectivenessScore(request.effectivenessScore() != null ? request.effectivenessScore() : 1.0)
                .build();

        OperationalIncident saved = incidentRepository.save(incident);
        vectorStore.indexIncident(saved);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/incidents/similar")
    public ResponseEntity<List<HistoricalIncidentPrecedent>> findSimilarIncidents(
            @PathVariable UUID simulationId,
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(ragService.searchByQuery(query, limit));
    }

    @PostMapping("/recommend")
    public ResponseEntity<AIDispatchRecommendation> getRecommendation(
            @PathVariable UUID simulationId,
            @Valid @RequestBody EvaluateAutopilotRequest request) {
        Conflict conflict = buildConflictFromRequest(request);
        return ResponseEntity.ok(dispatchAdvisor.recommend(simulationId, conflict));
    }

    @PostMapping("/autopilot/evaluate")
    public ResponseEntity<RoutingDecision> evaluateAutopilot(
            @PathVariable UUID simulationId,
            @Valid @RequestBody EvaluateAutopilotRequest request) {
        Conflict conflict = buildConflictFromRequest(request);
        AIDispatchRecommendation recommendation = dispatchAdvisor.recommend(simulationId, conflict);
        RoutingDecision routing = decisionRouter.routeAndExecute(simulationId, recommendation, conflict, request.delayMinutes());
        return ResponseEntity.ok(routing);
    }

    private Conflict buildConflictFromRequest(EvaluateAutopilotRequest request) {
        TrainCatalogDto trainA = masterCatalogService.getTrainById(request.trainAId().toString());
        if (trainA == null) {
            trainA = TrainCatalogDto.builder().id(request.trainAId().toString()).trainNumber("12951").trainType("EXPRESS").build();
        }
        TrainCatalogDto trainB = null;
        if (request.trainBId() != null) {
            trainB = masterCatalogService.getTrainById(request.trainBId().toString());
            if (trainB == null) {
                trainB = TrainCatalogDto.builder().id(request.trainBId().toString()).trainNumber("12002").trainType("SUPERFAST").build();
            }
        }
        ConflictType type = request.conflictType() != null ? request.conflictType() : ConflictType.TRACK_OVERLAP;

        return Conflict.of(
                type,
                request.description() != null ? request.description() : "Operational conflict",
                UUID.randomUUID(),
                Instant.now(),
                Instant.now().plusSeconds(600),
                trainA,
                trainB
        );
    }
}
