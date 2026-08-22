package com.railconnect.simulation_service.passenger.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
@RequiredArgsConstructor
@Slf4j
public class PassengerNotificationService {

    private final SimpMessagingTemplate messagingTemplate;
    private final List<PassengerAlert> alertHistory = new CopyOnWriteArrayList<>();

    public void sendDelayAlert(UUID trainOperationId, String trainNumber, UUID stationId, int delayMinutes) {
        String title = String.format("Train %s Running Delayed", trainNumber);
        String message = String.format("Train %s is running approximately %d minutes behind schedule.", trainNumber, delayMinutes);

        broadcast(new PassengerAlert(
                UUID.randomUUID(),
                trainOperationId,
                trainNumber,
                stationId,
                "DELAY_ALERT",
                title,
                message,
                Instant.now()
        ));
    }

    public void sendPlatformChangeAlert(UUID trainOperationId, String trainNumber, UUID stationId, String newPlatform) {
        String title = String.format("Platform Change for Train %s", trainNumber);
        String message = String.format("Attention Passengers: Train %s will now arrive/depart from Platform %s.", trainNumber, newPlatform);

        broadcast(new PassengerAlert(
                UUID.randomUUID(),
                trainOperationId,
                trainNumber,
                stationId,
                "PLATFORM_CHANGE",
                title,
                message,
                Instant.now()
        ));
    }

    public void sendArrivalImminentAlert(UUID trainOperationId, String trainNumber, UUID stationId, String platform) {
        String title = String.format("Train %s Approaching", trainNumber);
        String message = String.format("Train %s is approaching the station on Platform %s.", trainNumber, platform);

        broadcast(new PassengerAlert(
                UUID.randomUUID(),
                trainOperationId,
                trainNumber,
                stationId,
                "ARRIVAL_IMMINENT",
                title,
                message,
                Instant.now()
        ));
    }

    private void broadcast(PassengerAlert alert) {
        alertHistory.add(alert);
        log.info("Broadcasting passenger alert: type={}, train={}, station={}",
                alert.alertType(), alert.trainNumber(), alert.affectedStationId());

        if (messagingTemplate != null) {
            if (alert.affectedStationId() != null) {
                messagingTemplate.convertAndSend("/topic/passenger.station." + alert.affectedStationId(), alert);
            }
            if (alert.trainOperationId() != null) {
                messagingTemplate.convertAndSend("/topic/passenger.train." + alert.trainOperationId(), alert);
            }
        }
    }

    public List<PassengerAlert> getAlertHistory() {
        return Collections.unmodifiableList(alertHistory);
    }
}
