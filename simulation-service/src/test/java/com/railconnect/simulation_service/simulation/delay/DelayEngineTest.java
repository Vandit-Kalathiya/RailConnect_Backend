package com.railconnect.simulation_service.simulation.delay;

import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DelayEventRepository;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DelayEngineTest {

    private DelayDistribution delayDistribution;
    private DelayEventRepository delayEventRepository;
    private TrainRuntimeManager trainRuntimeManager;
    private com.railconnect.simulation_service.events.SimulationEventPublisher simulationEventPublisher;
    private DelayEngine delayEngine;

    @BeforeEach
    void setUp() {
        delayDistribution = Mockito.mock(DelayDistribution.class);
        delayEventRepository = Mockito.mock(DelayEventRepository.class);
        trainRuntimeManager = Mockito.mock(TrainRuntimeManager.class);
        simulationEventPublisher = Mockito.mock(com.railconnect.simulation_service.events.SimulationEventPublisher.class);
        delayEngine = new DelayEngine(delayDistribution, delayEventRepository, trainRuntimeManager, simulationEventPublisher);
    }

    @Test
    @DisplayName("Primary delay injects event and extends scheduled dwell")
    void injectPrimaryDelay() {
        UUID simId = UUID.randomUUID();
        UUID trainOpId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();

        TrainRuntimeState state = TrainRuntimeState.builder()
                .trainOperationId(trainOpId)
                .trainNumber("12951")
                .state(TrainLifecycleState.DWELLING)
                .currentSectionId(sectionId)
                .delayMinutes(0)
                .build();

        Instant now = Instant.parse("2026-09-19T06:00:00Z");
        Duration scheduledDwell = Duration.ofMinutes(3);

        when(delayDistribution.sample(any(Long.class)))
                .thenReturn(new DelayDistribution.DelaySample(8, DelayCause.SIGNAL_DELAY, DelaySeverity.HIGH));

        Duration actualDwell = delayEngine.calculateActualDwell(simId, state, scheduledDwell, now);

        assertEquals(11, actualDwell.toMinutes());
        assertEquals(8, state.getDelayMinutes());

        ArgumentCaptor<DelayEvent> captor = ArgumentCaptor.forClass(DelayEvent.class);
        verify(delayEventRepository, times(1)).save(captor.capture());

        DelayEvent saved = captor.getValue();
        assertEquals(8, saved.getDelayMinutes());
        assertEquals(DelayCause.SIGNAL_DELAY, saved.getCause());
        assertEquals(trainOpId, saved.getTrainOperationId());
    }

    @Test
    @DisplayName("Delay propagation generates cascaded events for following trains")
    void propagateCascadedDelay() {
        UUID simId = UUID.randomUUID();
        UUID train1Id = UUID.randomUUID();
        UUID train2Id = UUID.randomUUID();
        UUID sharedSectionId = UUID.randomUUID();

        TrainRuntimeState train1 = TrainRuntimeState.builder()
                .trainOperationId(train1Id)
                .trainNumber("12951")
                .currentSectionId(sharedSectionId)
                .delayMinutes(10)
                .build();

        TrainRuntimeState train2 = TrainRuntimeState.builder()
                .trainOperationId(train2Id)
                .trainNumber("12953")
                .currentSectionId(sharedSectionId)
                .delayMinutes(0)
                .build();

        when(trainRuntimeManager.getActiveStates()).thenReturn(List.of(train1, train2));

        DelayEvent primary = DelayEvent.createPrimary(
                simId, train1Id, DelayCause.TRACK_CONGESTION, Instant.now(), 10, sharedSectionId, DelaySeverity.HIGH);

        delayEngine.propagateDelay(primary, train1);

        assertEquals(8, train2.getDelayMinutes()); // 10 - 2 = 8 inherited minutes

        ArgumentCaptor<DelayEvent> captor = ArgumentCaptor.forClass(DelayEvent.class);
        verify(delayEventRepository, times(1)).save(captor.capture());

        DelayEvent cascaded = captor.getValue();
        assertEquals(DelayCause.CASCADED, cascaded.getCause());
        assertEquals(train2Id, cascaded.getTrainOperationId());
        assertEquals(primary.getId(), cascaded.getParentDelayId());
    }
}
