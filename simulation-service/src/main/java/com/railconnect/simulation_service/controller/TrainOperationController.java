package com.railconnect.simulation_service.controller;

import com.railconnect.simulation_service.domain.exception.SimulationDomainException;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.DelayEventRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import com.railconnect.simulation_service.simulation.delay.DelayEvent;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeManager;
import com.railconnect.simulation_service.simulation.state.TrainRuntimeState;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/simulations/{simulationId}/trains")
@RequiredArgsConstructor
public class TrainOperationController {

    private final TrainOperationRepository trainOperationRepository;
    private final ScheduleStopRepository scheduleStopRepository;
    private final DelayEventRepository delayEventRepository;
    private final TrainRuntimeManager trainRuntimeManager;

    @GetMapping
    public ResponseEntity<List<TrainOperation>> listTrains(@PathVariable UUID simulationId) {
        return ResponseEntity.ok(trainOperationRepository.findBySimulationId(simulationId));
    }

    @GetMapping("/live")
    public ResponseEntity<List<TrainRuntimeState>> listLiveTrains(@PathVariable UUID simulationId) {
        return ResponseEntity.ok(trainRuntimeManager.getActiveStates());
    }

    @GetMapping("/{operationId}")
    public ResponseEntity<TrainRuntimeState> getLiveTrain(
            @PathVariable UUID simulationId,
            @PathVariable UUID operationId) {
        TrainRuntimeState state = trainRuntimeManager.get(operationId);
        if (state != null) {
            return ResponseEntity.ok(state);
        }
        return trainOperationRepository.findById(operationId)
                .map(TrainRuntimeState::fromOperation)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new com.railconnect.common.exception.ResourceNotFoundException("Train operation not found: " + operationId));
    }

    @GetMapping("/{operationId}/stops")
    public ResponseEntity<List<ScheduleStop>> getStops(
            @PathVariable UUID simulationId,
            @PathVariable UUID operationId) {
        return ResponseEntity.ok(scheduleStopRepository.findByTrainOperationIdOrderByStopSequenceAsc(operationId));
    }

    @GetMapping("/{operationId}/delays")
    public ResponseEntity<List<DelayEvent>> getDelays(
            @PathVariable UUID simulationId,
            @PathVariable UUID operationId) {
        return ResponseEntity.ok(delayEventRepository.findByTrainOperationIdOrderByStartTimeAsc(operationId));
    }
}
