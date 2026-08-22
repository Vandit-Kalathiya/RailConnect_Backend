package com.railconnect.simulation_service.websocket;

import com.railconnect.simulation_service.dispatch.DispatchDecision;
import com.railconnect.simulation_service.events.ClockTickEvent;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class SimulationWebSocketPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public void broadcastTick(UUID simulationId, ClockTickEvent tickEvent) {
        if (simulationId == null || tickEvent == null) return;
        String destination = "/topic/simulation.live." + simulationId;
        messagingTemplate.convertAndSend(destination, tickEvent);
    }

    public void broadcastTrainUpdate(UUID trainOperationId, TrainRuntimeState state) {
        if (trainOperationId == null || state == null) return;
        String destination = "/topic/train." + trainOperationId;
        messagingTemplate.convertAndSend(destination, state);
    }

    public void broadcastDispatchDecision(UUID simulationId, DispatchDecision decision) {
        if (simulationId == null || decision == null) return;
        String destination = "/topic/dispatch." + simulationId;
        messagingTemplate.convertAndSend(destination, decision);
    }
}
