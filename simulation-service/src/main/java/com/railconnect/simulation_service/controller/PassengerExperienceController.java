package com.railconnect.simulation_service.controller;

import com.railconnect.simulation_service.passenger.display.StationDisplayBoard;
import com.railconnect.simulation_service.passenger.display.StationDisplayBoardService;
import com.railconnect.simulation_service.passenger.inventory.CoachInventoryDto;
import com.railconnect.simulation_service.passenger.inventory.SeatInventorySynchronizer;
import com.railconnect.simulation_service.passenger.inventory.TrainOccupancySummary;
import com.railconnect.simulation_service.passenger.notification.PassengerAlert;
import com.railconnect.simulation_service.passenger.notification.PassengerNotificationService;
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
@RequestMapping("/api/v1/simulations/{simulationId}")
@RequiredArgsConstructor
public class PassengerExperienceController {

    private final StationDisplayBoardService displayBoardService;
    private final PassengerNotificationService notificationService;
    private final SeatInventorySynchronizer seatInventorySynchronizer;
    private final TrainRuntimeManager trainRuntimeManager;

    @GetMapping("/stations/{stationCodeOrId}/display-board")
    public ResponseEntity<StationDisplayBoard> getDisplayBoard(
            @PathVariable UUID simulationId,
            @PathVariable String stationCodeOrId) {
        return ResponseEntity.ok(displayBoardService.getDisplayBoard(stationCodeOrId));
    }

    @GetMapping("/trains/{operationId}/eta")
    public ResponseEntity<TrainRuntimeState> getTrainEta(
            @PathVariable UUID simulationId,
            @PathVariable UUID operationId) {
        TrainRuntimeState state = trainRuntimeManager.get(operationId);
        return ResponseEntity.ok(state);
    }

    @GetMapping("/trains/{operationId}/inventory")
    public ResponseEntity<TrainOccupancySummary> getTrainInventory(
            @PathVariable UUID simulationId,
            @PathVariable UUID operationId) {
        return ResponseEntity.ok(seatInventorySynchronizer.getTrainOccupancySummary(operationId));
    }

    @GetMapping("/coaches/{coachId}/seats")
    public ResponseEntity<CoachInventoryDto> getCoachSeats(
            @PathVariable UUID simulationId,
            @PathVariable UUID coachId) {
        return ResponseEntity.ok(seatInventorySynchronizer.getCoachInventory(coachId));
    }

    @GetMapping("/alerts")
    public ResponseEntity<List<PassengerAlert>> getRecentAlerts(@PathVariable UUID simulationId) {
        return ResponseEntity.ok(notificationService.getAlertHistory());
    }
}
