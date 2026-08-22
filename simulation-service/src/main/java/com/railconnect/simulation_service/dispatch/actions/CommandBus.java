package com.railconnect.simulation_service.dispatch.actions;

import com.railconnect.simulation_service.dispatch.DispatchActionType;
import com.railconnect.simulation_service.dispatch.DispatchDecision;
import com.railconnect.simulation_service.domain.exception.SimulationDomainException;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DispatchDecisionRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class CommandBus {

    private final TrainOperationRepository operationRepository;
    private final DispatchDecisionRepository dispatchDecisionRepository;
    private final TrainRuntimeManager trainRuntimeManager;
    private final com.railconnect.simulation_service.events.SimulationEventPublisher simulationEventPublisher;
    private final com.railconnect.simulation_service.websocket.SimulationWebSocketPublisher simulationWebSocketPublisher;

    @Transactional
    public void dispatch(Command cmd) {
        if (cmd == null) {
            throw new IllegalArgumentException("Command must not be null");
        }

        UUID opId = cmd.targetOperationId();
        TrainOperation op = operationRepository.findById(opId)
                .orElseThrow(() -> new SimulationDomainException("Train operation not found: " + opId));

        TrainRuntimeState runtimeState = trainRuntimeManager.get(opId);

        log.info("Dispatching command: type={}, target={}, actor={}",
                cmd.getClass().getSimpleName(), op.getTrainNumber(), cmd.actor());

        if (cmd instanceof HoldTrainCommand hold) {
            handleHold(op, runtimeState, hold);
        } else if (cmd instanceof ReleaseTrainCommand release) {
            handleRelease(op, runtimeState, release);
        } else if (cmd instanceof AssignPlatformCommand assign) {
            handleAssignPlatform(op, runtimeState, assign);
        } else if (cmd instanceof ChangePriorityCommand prio) {
            handleChangePriority(op, runtimeState, prio);
        } else if (cmd instanceof InjectDelayCommand delay) {
            handleInjectDelay(op, runtimeState, delay);
        } else if (cmd instanceof ResolveConflictCommand resolve) {
            handleResolveConflict(op, runtimeState, resolve);
        }

        operationRepository.save(op);
    }

    private void recordDecision(DispatchDecision decision) {
        dispatchDecisionRepository.save(decision);
        if (simulationWebSocketPublisher != null) {
            simulationWebSocketPublisher.broadcastDispatchDecision(decision.getSimulationId(), decision);
        }
        if (simulationEventPublisher != null) {
            simulationEventPublisher.publishDispatchDecision(new com.railconnect.simulation_service.events.DispatchDecisionEvent(
                    decision.getId(),
                    decision.getSimulationId(),
                    decision.getTrainOperationId(),
                    decision.getActionType(),
                    decision.getHoldDurationSeconds(),
                    decision.getAssignedPlatformId(),
                    decision.getNewPriority(),
                    decision.getRationale(),
                    decision.getActor(),
                    Instant.now()
            ));
        }
    }

    private void handleHold(TrainOperation op, TrainRuntimeState runtime, HoldTrainCommand cmd) {
        if (op.getState() == TrainLifecycleState.RUNNING || op.getState() == TrainLifecycleState.DWELLING || op.getState() == TrainLifecycleState.DELAYED) {
            op.transitionTo(TrainLifecycleState.HELD);
            if (runtime != null) {
                runtime.setState(TrainLifecycleState.HELD);
            }
        }
        recordDecision(DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(op.getSimulationId())
                .trainOperationId(op.getId())
                .actionType(DispatchActionType.HOLD)
                .holdDurationSeconds(cmd.holdDuration() != null ? (int) cmd.holdDuration().toSeconds() : 300)
                .rationale(cmd.reason())
                .actor(cmd.actor())
                .build());
    }

    private void handleRelease(TrainOperation op, TrainRuntimeState runtime, ReleaseTrainCommand cmd) {
        if (op.getState() == TrainLifecycleState.HELD || op.getState() == TrainLifecycleState.SIDELINED) {
            op.transitionTo(TrainLifecycleState.RUNNING);
            if (runtime != null) {
                runtime.setState(TrainLifecycleState.RUNNING);
            }
        }
        recordDecision(DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(op.getSimulationId())
                .trainOperationId(op.getId())
                .actionType(DispatchActionType.RELEASE)
                .rationale(cmd.reason())
                .actor(cmd.actor())
                .build());
    }

    private void handleAssignPlatform(TrainOperation op, TrainRuntimeState runtime, AssignPlatformCommand cmd) {
        op.setCurrentPlatformId(cmd.platformId());
        if (runtime != null) {
            runtime.setCurrentPlatformId(cmd.platformId());
        }
        recordDecision(DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(op.getSimulationId())
                .trainOperationId(op.getId())
                .actionType(DispatchActionType.CHANGE_PLATFORM)
                .assignedPlatformId(cmd.platformId())
                .rationale(cmd.reason())
                .actor(cmd.actor())
                .build());
    }

    private void handleChangePriority(TrainOperation op, TrainRuntimeState runtime, ChangePriorityCommand cmd) {
        op.updatePriority(cmd.newPriority());
        if (runtime != null) {
            runtime.setCurrentPriority(cmd.newPriority());
        }
        recordDecision(DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(op.getSimulationId())
                .trainOperationId(op.getId())
                .actionType(DispatchActionType.CHANGE_PRIORITY)
                .newPriority(cmd.newPriority())
                .rationale(cmd.reason())
                .actor(cmd.actor())
                .build());
    }

    private void handleInjectDelay(TrainOperation op, TrainRuntimeState runtime, InjectDelayCommand cmd) {
        op.applyDelay(cmd.delayMinutes());
        if (runtime != null) {
            runtime.setDelayMinutes(runtime.getDelayMinutes() + cmd.delayMinutes());
            if (runtime.getState() == TrainLifecycleState.RUNNING) {
                runtime.setState(TrainLifecycleState.DELAYED);
            }
        }
    }

    private void handleResolveConflict(TrainOperation op, TrainRuntimeState runtime, ResolveConflictCommand cmd) {
        recordDecision(DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(op.getSimulationId())
                .trainOperationId(op.getId())
                .actionType(DispatchActionType.PROCEED)
                .rationale(String.format("Conflict %s resolved via %s", cmd.conflictId(), cmd.resolutionStrategy()))
                .actor(cmd.actor())
                .build());
    }
}
