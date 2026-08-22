package com.railconnect.simulation_service.dispatch;

import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.dispatch.actions.CommandBus;
import com.railconnect.simulation_service.dispatch.actions.HoldTrainCommand;
import com.railconnect.simulation_service.dispatch.actions.ReleaseTrainCommand;
import com.railconnect.simulation_service.dispatch.priority.JunctionArbiter;
import com.railconnect.simulation_service.dispatch.priority.PriorityEngine;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class Dispatcher {

    private final PriorityEngine priorityEngine;
    private final JunctionArbiter junctionArbiter;
    private final CommandBus commandBus;
    private final com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository trainOperationRepository;

    public void resolveRuntimeConflicts(UUID simulationId, List<Conflict> conflicts) {
        if (conflicts == null || conflicts.isEmpty()) {
            return;
        }

        for (Conflict conflict : conflicts) {
            resolveSingleConflict(simulationId, conflict);
        }
    }

    public void resolveSingleConflict(UUID simulationId, Conflict conflict) {
        if (conflict == null) {
            return;
        }

        log.info("Dispatcher evaluating conflict: type={}, desc={}", conflict.type(), conflict.description());

        switch (conflict.type()) {
            case TRACK_OVERLAP, HEADWAY_VIOLATION -> {
                DispatchDecision decision = priorityEngine.decide(simulationId, conflict);
                if (decision != null && decision.getActionType() == DispatchActionType.HOLD) {
                    UUID targetOpId = resolveOperationId(decision.getTrainOperationId(), simulationId);
                    if (targetOpId != null) {
                        commandBus.dispatch(new HoldTrainCommand(
                                targetOpId,
                                Duration.ofSeconds(decision.getHoldDurationSeconds() != null ? decision.getHoldDurationSeconds() : 300),
                                decision.getRationale(),
                                "DISPATCHER"
                        ));
                    }
                }
            }
            case JUNCTION_CONFLICT -> {
                TrainCatalogDto trainA = conflict.trainA();
                TrainCatalogDto trainB = conflict.trainB();
                UUID junctionId = conflict.affectedResourceId();

                UUID trainAUuid = trainA != null ? parseOrGenerateUuid(trainA.getId()) : null;
                if (trainAUuid != null && junctionArbiter.tryReserve(junctionId, trainAUuid)) {
                    if (trainB != null) {
                        UUID targetOpId = resolveOperationId(parseOrGenerateUuid(trainB.getId()), simulationId);
                        if (targetOpId != null) {
                            commandBus.dispatch(new HoldTrainCommand(
                                    targetOpId,
                                    Duration.ofMinutes(3),
                                    "Junction reservation: waiting for clearance",
                                    "DISPATCHER"
                                ));
                        }
                    }
                }
            }
            default -> {
                if (conflict.trainA() != null) {
                    UUID targetOpId = resolveOperationId(parseOrGenerateUuid(conflict.trainA().getId()), simulationId);
                    if (targetOpId != null) {
                        commandBus.dispatch(new HoldTrainCommand(
                                targetOpId,
                                Duration.ofMinutes(5),
                                conflict.description(),
                                "DISPATCHER"
                        ));
                    }
                }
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

    public void manualHoldTrain(UUID trainOperationId, Duration duration, String reason, String actor) {
        commandBus.dispatch(new HoldTrainCommand(trainOperationId, duration, reason, actor != null ? actor : "OPERATOR"));
    }

    public void manualReleaseTrain(UUID trainOperationId, String reason, String actor) {
        commandBus.dispatch(new ReleaseTrainCommand(trainOperationId, reason, actor != null ? actor : "OPERATOR"));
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
