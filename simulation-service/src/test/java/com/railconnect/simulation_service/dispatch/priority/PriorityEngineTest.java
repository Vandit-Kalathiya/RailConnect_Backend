package com.railconnect.simulation_service.dispatch.priority;

import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.dispatch.DispatchActionType;
import com.railconnect.simulation_service.dispatch.DispatchDecision;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import com.railconnect.simulation_service.scheduling.conflict.ConflictType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriorityEngineTest {

    private PriorityEngine priorityEngine;

    @BeforeEach
    void setUp() {
        priorityEngine = new PriorityEngine();
    }

    @Test
    @DisplayName("Higher priority train proceeds while lower priority train is held")
    void higherPriorityTrainProceeds() {
        UUID simId = UUID.randomUUID();
        UUID pId = UUID.randomUUID();

        TrainCatalogDto rajdhani = TrainCatalogDto.builder()
                .id(UUID.randomUUID().toString())
                .trainNumber("12951")
                .trainType("RAJDHANI")
                .build();

        TrainCatalogDto passenger = TrainCatalogDto.builder()
                .id(pId.toString())
                .trainNumber("59049")
                .trainType("PASSENGER")
                .build();

        Conflict conflict = Conflict.of(
                ConflictType.TRACK_OVERLAP,
                "Section contention",
                UUID.randomUUID(),
                Instant.now(),
                Instant.now().plusSeconds(600),
                rajdhani,
                passenger
        );

        DispatchDecision decision = priorityEngine.decide(simId, conflict);

        assertNotNull(decision);
        assertEquals(DispatchActionType.HOLD, decision.getActionType());
        assertEquals(pId, decision.getTrainOperationId());
        assertTrue(decision.getRationale().contains("12951"));
    }
}
