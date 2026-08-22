package com.railconnect.simulation_service.ai.routing;

import com.railconnect.simulation_service.ai.copilot.AIDispatchRecommendation;
import com.railconnect.simulation_service.ai.safety.DeterministicSafetyValidator;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.dispatch.DispatchActionType;
import com.railconnect.simulation_service.dispatch.actions.CommandBus;
import com.railconnect.simulation_service.dispatch.actions.HoldTrainCommand;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import com.railconnect.simulation_service.scheduling.conflict.ConflictType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DecisionRouterTest {

    private DeterministicSafetyValidator safetyValidator;
    private CommandBus commandBus;
    private TrainOperationRepository trainOperationRepository;
    private DecisionRouter decisionRouter;

    private UUID simId;
    private TrainCatalogDto rajdhani;
    private TrainCatalogDto passenger;
    private Conflict conflict;

    @BeforeEach
    void setUp() {
        safetyValidator = new DeterministicSafetyValidator();
        commandBus = Mockito.mock(CommandBus.class);
        trainOperationRepository = Mockito.mock(TrainOperationRepository.class);
        decisionRouter = new DecisionRouter(safetyValidator, commandBus, trainOperationRepository);

        simId = UUID.randomUUID();
        rajdhani = TrainCatalogDto.builder().id(UUID.randomUUID().toString()).trainNumber("12951").trainType("RAJDHANI").build();
        passenger = TrainCatalogDto.builder().id(UUID.randomUUID().toString()).trainNumber("59049").trainType("PASSENGER").build();

        conflict = Conflict.of(
                ConflictType.TRACK_OVERLAP,
                "Track contention",
                UUID.randomUUID(),
                Instant.now(),
                Instant.now().plusSeconds(600),
                rajdhani,
                passenger
        );
    }

    @Test
    @DisplayName("Low severity delay (<= 5 min) is automatically executed by Autopilot")
    void lowSeverityAutoExecutedByAutopilot() {
        UUID targetId = UUID.fromString(passenger.getId());
        AIDispatchRecommendation rec = new AIDispatchRecommendation(
                UUID.randomUUID(),
                DispatchActionType.HOLD,
                targetId,
                "59049",
                "Hold passenger for Rajdhani passage",
                0.92,
                List.of(),
                List.of(),
                180,
                null
        );

        RoutingDecision decision = decisionRouter.routeAndExecute(simId, rec, conflict, 3); // 3 min delay

        assertTrue(decision.autoExecuted());
        assertEquals("AUTOPILOT", decision.executionMode());
        verify(commandBus).dispatch(any(HoldTrainCommand.class));
    }

    @Test
    @DisplayName("High severity delay (> 15 min) is routed to Manual Operator Review")
    void highSeverityRoutedToManualReview() {
        UUID targetId = UUID.fromString(passenger.getId());
        AIDispatchRecommendation rec = new AIDispatchRecommendation(
                UUID.randomUUID(),
                DispatchActionType.HOLD,
                targetId,
                "59049",
                "Hold passenger for clearance",
                0.90,
                List.of(),
                List.of(),
                300,
                null
        );

        RoutingDecision decision = decisionRouter.routeAndExecute(simId, rec, conflict, 25); // 25 min delay

        assertFalse(decision.autoExecuted());
        assertEquals("MANUAL_REVIEW", decision.executionMode());
        verify(commandBus, never()).dispatch(any());
    }
}
