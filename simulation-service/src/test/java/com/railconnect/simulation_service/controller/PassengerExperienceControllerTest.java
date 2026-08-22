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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PassengerExperienceControllerTest {

    private MockMvc mockMvc;

    private StationDisplayBoardService displayBoardService;
    private PassengerNotificationService notificationService;
    private SeatInventorySynchronizer seatInventorySynchronizer;
    private TrainRuntimeManager trainRuntimeManager;

    @BeforeEach
    void setUp() {
        displayBoardService = Mockito.mock(StationDisplayBoardService.class);
        notificationService = Mockito.mock(PassengerNotificationService.class);
        seatInventorySynchronizer = Mockito.mock(SeatInventorySynchronizer.class);
        trainRuntimeManager = Mockito.mock(TrainRuntimeManager.class);

        PassengerExperienceController controller = new PassengerExperienceController(
                displayBoardService, notificationService, seatInventorySynchronizer, trainRuntimeManager);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("GET /stations/{stationCode}/display-board returns station arrival and departure boards")
    void getDisplayBoard() throws Exception {
        UUID simId = UUID.randomUUID();
        String stationCode = "BRC";

        StationDisplayBoard board = new StationDisplayBoard(
                UUID.randomUUID(), "BRC", "Vadodara", Instant.now(), List.of(), List.of());

        when(displayBoardService.getDisplayBoard(stationCode)).thenReturn(board);

        mockMvc.perform(get("/api/v1/simulations/{simId}/stations/{stationCode}/display-board", simId, stationCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stationCode").value("BRC"))
                .andExpect(jsonPath("$.stationName").value("Vadodara"));
    }

    @Test
    @DisplayName("GET /trains/{id}/inventory returns train capacity summary")
    void getTrainInventory() throws Exception {
        UUID simId = UUID.randomUUID();
        UUID opId = UUID.randomUUID();

        TrainOccupancySummary summary = new TrainOccupancySummary(
                opId, "12951", 100, 75, 25, 75.0, Map.of(), Map.of());

        when(seatInventorySynchronizer.getTrainOccupancySummary(opId)).thenReturn(summary);

        mockMvc.perform(get("/api/v1/simulations/{simId}/trains/{opId}/inventory", simId, opId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainNumber").value("12951"))
                .andExpect(jsonPath("$.totalCapacity").value(100))
                .andExpect(jsonPath("$.totalReserved").value(75));
    }

    @Test
    @DisplayName("GET /alerts returns recent passenger disruption alerts")
    void getRecentAlerts() throws Exception {
        UUID simId = UUID.randomUUID();
        PassengerAlert alert = new PassengerAlert(
                UUID.randomUUID(), UUID.randomUUID(), "12951", UUID.randomUUID(),
                "DELAY_ALERT", "Delayed", "Running 10 min late", Instant.now());

        when(notificationService.getAlertHistory()).thenReturn(List.of(alert));

        mockMvc.perform(get("/api/v1/simulations/{simId}/alerts", simId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trainNumber").value("12951"))
                .andExpect(jsonPath("$[0].alertType").value("DELAY_ALERT"));
    }
}
