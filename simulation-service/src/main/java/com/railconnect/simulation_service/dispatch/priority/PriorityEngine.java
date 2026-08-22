package com.railconnect.simulation_service.dispatch.priority;

import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.dispatch.DispatchDecision;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Component
public class PriorityEngine {

    public DispatchDecision decide(UUID simulationId, Conflict conflict) {
        if (conflict == null || conflict.trainA() == null) {
            return null;
        }

        TrainCatalogDto trainA = conflict.trainA();
        TrainCatalogDto trainB = conflict.trainB();

        UUID trainAUuid = parseOrGenerateUuid(trainA.getId());

        if (trainB == null) {
            return DispatchDecision.hold(simulationId, trainAUuid, Duration.ofMinutes(5), conflict.description());
        }

        TrainCatalogDto winner = trainA;
        TrainCatalogDto loser = trainB;

        String rationale = String.format("Priority arbitration: Train %s given precedence over Train %s",
                winner.getTrainNumber(), loser.getTrainNumber());

        return DispatchDecision.hold(simulationId, parseOrGenerateUuid(loser.getId()), Duration.ofMinutes(5), rationale);
    }

    private UUID parseOrGenerateUuid(String id) {
        if (id == null) return UUID.randomUUID();
        try {
            return UUID.fromString(id);
        } catch (Exception e) {
            return UUID.nameUUIDFromBytes(id.getBytes());
        }
    }
}
