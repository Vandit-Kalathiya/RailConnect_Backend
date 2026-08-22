package com.railconnect.simulation_service.ai.safety;

import com.railconnect.simulation_service.ai.copilot.AIDispatchRecommendation;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.dispatch.DispatchActionType;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class DeterministicSafetyValidator {

    public ValidationResult validate(AIDispatchRecommendation recommendation, Conflict conflict) {
        if (recommendation == null) {
            return ValidationResult.invalid("Null recommendation", DispatchActionType.HOLD);
        }

        // Rule 1: Priority Inversion Guard
        if (conflict != null && conflict.trainA() != null && conflict.trainB() != null) {
            TrainCatalogDto trainA = conflict.trainA();
            TrainCatalogDto trainB = conflict.trainB();

            // Train priority logic
            if (recommendation.recommendedAction() == DispatchActionType.HOLD &&
                recommendation.targetTrainNumber() != null &&
                recommendation.targetTrainNumber().equals(trainA.getTrainNumber()) &&
                "VANDE_BHARAT".equalsIgnoreCase(trainA.getTrainType())) {

                String reason = String.format("Deterministic Safety Violation: Priority inversion detected. AI attempted to hold premium express train %s",
                        trainA.getTrainNumber());
                log.warn(reason);
                return ValidationResult.invalid(reason, DispatchActionType.HOLD);
            }
        }

        // Rule 2: Minimum Confidence Threshold
        if (recommendation.confidenceScore() < 0.60) {
            String reason = String.format("Confidence score %.2f below safety threshold of 0.60", recommendation.confidenceScore());
            return ValidationResult.invalid(reason, DispatchActionType.HOLD);
        }

        return ValidationResult.valid("All deterministic safety checks passed successfully");
    }
}
