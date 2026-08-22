package com.railconnect.simulation_service.simulation.delay;

import com.railconnect.simulation_service.infrastructure.persistence.repository.DelayEventRepository;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class DelayEngine {

    private final DelayDistribution delayDistribution;
    private final DelayEventRepository delayEventRepository;
    private final TrainRuntimeManager trainRuntimeManager;
    private final com.railconnect.simulation_service.events.SimulationEventPublisher simulationEventPublisher;

    public Duration calculateActualDwell(UUID simulationId, TrainRuntimeState state, Duration scheduledDwell, Instant now) {
        if (state == null) {
            return scheduledDwell;
        }

        long seed = state.getTrainOperationId().hashCode() ^ (now != null ? now.getEpochSecond() : 0);
        DelayDistribution.DelaySample sample = delayDistribution.sample(seed);

        if (sample.minutes() <= 0) {
            return scheduledDwell;
        }

        DelayEvent primary = DelayEvent.createPrimary(
                simulationId,
                state.getTrainOperationId(),
                sample.cause(),
                now,
                sample.minutes(),
                state.getCurrentSectionId(),
                sample.severity()
        );
        delayEventRepository.save(primary);

        state.setDelayMinutes(state.getDelayMinutes() + sample.minutes());
        log.info("Primary delay injected: train={}, minutes={}, cause={}",
                state.getTrainNumber(), sample.minutes(), sample.cause());

        if (simulationEventPublisher != null) {
            simulationEventPublisher.publishDelayEvent(new com.railconnect.simulation_service.events.DelayInjectedEvent(
                    primary.getId(),
                    simulationId,
                    state.getTrainOperationId(),
                    sample.cause(),
                    sample.minutes(),
                    sample.severity(),
                    null,
                    now
            ));
        }

        propagateDelay(primary, state);

        return scheduledDwell.plus(Duration.ofMinutes(sample.minutes()));
    }

    public void propagateDelay(DelayEvent primaryEvent, TrainRuntimeState delayedTrainState) {
        if (primaryEvent == null || delayedTrainState == null || primaryEvent.getAffectedSectionId() == null) {
            return;
        }

        UUID sectionId = primaryEvent.getAffectedSectionId();
        List<TrainRuntimeState> candidates = trainRuntimeManager.getActiveStates();

        for (TrainRuntimeState other : candidates) {
            if (other.getTrainOperationId().equals(delayedTrainState.getTrainOperationId())) {
                continue;
            }
            if (sectionId.equals(other.getCurrentSectionId())) {
                // Downstream following train on same section inherits delay
                int inheritedMinutes = Math.max(1, primaryEvent.getDelayMinutes() - 2);
                DelayEvent cascaded = DelayEvent.createCascaded(primaryEvent, other.getTrainOperationId(), inheritedMinutes);
                delayEventRepository.save(cascaded);

                other.setDelayMinutes(other.getDelayMinutes() + inheritedMinutes);
                log.info("Cascaded delay propagated: fromTrain={}, toTrain={}, inheritedMinutes={}",
                        delayedTrainState.getTrainNumber(), other.getTrainNumber(), inheritedMinutes);

                if (simulationEventPublisher != null) {
                    simulationEventPublisher.publishDelayEvent(new com.railconnect.simulation_service.events.DelayInjectedEvent(
                            cascaded.getId(),
                            primaryEvent.getSimulationId(),
                            other.getTrainOperationId(),
                            DelayCause.CASCADED,
                            inheritedMinutes,
                            primaryEvent.getSeverity(),
                            primaryEvent.getId(),
                            Instant.now()
                    ));
                }
            }
        }
    }
}
