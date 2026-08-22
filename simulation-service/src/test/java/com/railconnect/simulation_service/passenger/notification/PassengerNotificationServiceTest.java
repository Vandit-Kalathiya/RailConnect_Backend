package com.railconnect.simulation_service.passenger.notification;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class PassengerNotificationServiceTest {

    private SimpMessagingTemplate messagingTemplate;
    private PassengerNotificationService notificationService;

    @BeforeEach
    void setUp() {
        messagingTemplate = Mockito.mock(SimpMessagingTemplate.class);
        notificationService = new PassengerNotificationService(messagingTemplate);
    }

    @Test
    @DisplayName("Passenger alerts broadcast over WebSocket channels and append to history")
    void sendAlerts() {
        UUID opId = UUID.randomUUID();
        UUID stationId = UUID.randomUUID();

        notificationService.sendDelayAlert(opId, "12951", stationId, 15);
        notificationService.sendPlatformChangeAlert(opId, "12951", stationId, "4");
        notificationService.sendArrivalImminentAlert(opId, "12951", stationId, "4");

        List<PassengerAlert> history = notificationService.getAlertHistory();
        assertEquals(3, history.size());
        assertEquals("DELAY_ALERT", history.get(0).alertType());
        assertEquals("PLATFORM_CHANGE", history.get(1).alertType());
        assertEquals("ARRIVAL_IMMINENT", history.get(2).alertType());

        // Verify WebSocket broadcasts
        verify(messagingTemplate, times(3)).convertAndSend(eq("/topic/passenger.station." + stationId), any(PassengerAlert.class));
        verify(messagingTemplate, times(3)).convertAndSend(eq("/topic/passenger.train." + opId), any(PassengerAlert.class));
    }
}
