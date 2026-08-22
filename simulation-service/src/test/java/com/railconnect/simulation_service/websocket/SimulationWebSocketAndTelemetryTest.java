package com.railconnect.simulation_service.websocket;

import com.railconnect.simulation_service.dispatch.DispatchActionType;
import com.railconnect.simulation_service.dispatch.DispatchDecision;
import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.events.ClockTickEvent;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import com.railconnect.simulation_service.telemetry.InfluxTelemetryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

class SimulationWebSocketAndTelemetryTest {

    private SimpMessagingTemplate messagingTemplate;
    private SimulationWebSocketPublisher webSocketPublisher;
    private InfluxTelemetryService telemetryService;

    @BeforeEach
    void setUp() {
        messagingTemplate = Mockito.mock(SimpMessagingTemplate.class);
        webSocketPublisher = new SimulationWebSocketPublisher(messagingTemplate);
        telemetryService = new InfluxTelemetryService();
    }

    @Test
    @DisplayName("WebSocket publisher sends clock tick to /topic/simulation.live.{id}")
    void broadcastClockTick() {
        UUID simId = UUID.randomUUID();
        ClockTickEvent tick = new ClockTickEvent(
                simId, Instant.now(), 1.0, ClockMode.REAL_TIME, 5000000L, 0L, 10, Instant.now());

        webSocketPublisher.broadcastTick(simId, tick);
        verify(messagingTemplate).convertAndSend(eq("/topic/simulation.live." + simId), eq(tick));
    }

    @Test
    @DisplayName("WebSocket publisher sends train update to /topic/train.{opId}")
    void broadcastTrainUpdate() {
        UUID opId = UUID.randomUUID();
        TrainRuntimeState state = TrainRuntimeState.builder()
                .trainOperationId(opId)
                .trainNumber("12951")
                .state(TrainLifecycleState.RUNNING)
                .build();

        webSocketPublisher.broadcastTrainUpdate(opId, state);
        verify(messagingTemplate).convertAndSend(eq("/topic/train." + opId), eq(state));
    }

    @Test
    @DisplayName("WebSocket publisher sends dispatch decision to /topic/dispatch.{id}")
    void broadcastDispatchDecision() {
        UUID simId = UUID.randomUUID();
        DispatchDecision decision = DispatchDecision.builder()
                .id(UUID.randomUUID())
                .simulationId(simId)
                .trainOperationId(UUID.randomUUID())
                .actionType(DispatchActionType.HOLD)
                .build();

        webSocketPublisher.broadcastDispatchDecision(simId, decision);
        verify(messagingTemplate).convertAndSend(eq("/topic/dispatch." + simId), eq(decision));
    }

    @Test
    @DisplayName("InfluxTelemetryService safely degrades when disabled")
    void influxTelemetryDegradesGracefully() {
        assertFalse(telemetryService.isEnabled());
        // Recording when disabled does not throw exception
        telemetryService.recordTrainTelemetry(UUID.randomUUID(), new TrainRuntimeState());
        telemetryService.recordSimulationPerformance(UUID.randomUUID(), ClockMode.REAL_TIME, 5, 1000L, 0L);
    }
}
