package com.railconnect.simulation_service.ai.routing;

import com.railconnect.simulation_service.ai.copilot.AIDispatchRecommendation;
import com.railconnect.simulation_service.ai.safety.DeterministicSafetyValidator;
import com.railconnect.simulation_service.ai.safety.ValidationResult;
import com.railconnect.simulation_service.dispatch.actions.CommandBus;
import com.railconnect.simulation_service.dispatch.actions.HoldTrainCommand;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class DecisionRouter {

    private final DeterministicSafetyValidator safetyValidator;
    private final CommandBus commandBus;
    private final TrainOperationRepository trainOperationRepository;

    public RoutingDecision routeAndExecute(UUID simulationId, AIDispatchRecommendation recommendation, Conflict conflict, int delayMinutes) {
        if (recommendation == null) {
            return RoutingDecision.manualReview(null, "No recommendation available");
        }

        // 1. Mandatory Deterministic Safety Validation
        ValidationResult validation = safetyValidator.validate(recommendation, conflict);
        if (!validation.isValid()) {
            log.warn("AI recommendation failed deterministic safety: {}", validation.report());
            return RoutingDecision.manualReview(recommendation, "Safety check failed: " + validation.report());
        }

        // 2. Routing Logic based on Severity & Confidence
        if (delayMinutes <= 5) {
            // LOW severity: Autopilot auto-executes
            executeRecommendation(simulationId, recommendation, "AUTOPILOT");
            return RoutingDecision.autopilot(recommendation, "Low severity (<= 5 min) automatically executed via Autopilot");
        } else if (delayMinutes <= 15) {
            // MEDIUM severity: Autopilot if high confidence, else manual review
            if (recommendation.confidenceScore() >= 0.85) {
                executeRecommendation(simulationId, recommendation, "AUTOPILOT");
                return RoutingDecision.autopilot(recommendation, String.format("Medium severity with high confidence (%.2f) auto-executed", recommendation.confidenceScore()));
            } else {
                return RoutingDecision.manualReview(recommendation, String.format("Medium severity with moderate confidence (%.2f) routed to operator for verification", recommendation.confidenceScore()));
            }
        } else {
            // HIGH / CRITICAL severity (> 15 min): Always requires human operator sign-off
            return RoutingDecision.manualReview(recommendation, String.format("High disruption severity (%d min delay) requires operator sign-off", delayMinutes));
        }
    }

    private void executeRecommendation(UUID simulationId, AIDispatchRecommendation rec, String actor) {
        UUID opId = resolveOperationId(rec.targetTrainId(), simulationId);
        if (opId == null) return;

        switch (rec.recommendedAction()) {
            case HOLD -> {
                int secs = rec.suggestedHoldDurationSeconds() != null ? rec.suggestedHoldDurationSeconds() : 300;
                commandBus.dispatch(new HoldTrainCommand(opId, Duration.ofSeconds(secs), rec.rationale(), actor));
            }
            default -> {
                log.info("Action {} execution logged by router", rec.recommendedAction());
            }
        }
    }

    private UUID resolveOperationId(UUID targetId, UUID simulationId) {
        if (targetId == null) return null;
        if (trainOperationRepository.existsById(targetId)) {
            return targetId;
        }
        return trainOperationRepository.findFirstByTrainIdAndSimulationId(targetId.toString(), simulationId)
                .map(com.railconnect.simulation_service.domain.train.TrainOperation::getId)
                .orElse(targetId);
    }
}
