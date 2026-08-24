package com.railconnect.insight_service.event.consumer;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory cache of the most recent real-time operational signals consumed from Kafka
 * (live delay telemetry from {@code simulation-service}, seat-hold/booking activity from
 * {@code train-catalog-service}/{@code booking-service}). Used to ground AI predictions in
 * actual current state instead of letting the LLM invent it.
 * <p>
 * Single-instance, best-effort cache: acceptable for this service's current deployment
 * topology; a shared Redis-backed cache is the natural next step if insight-service is
 * scaled horizontally.
 */
@Service
public class OperationalSignalService {

    public record DelaySignal(String trainNumber, int delayMinutes, Instant observedAt) {
    }

    public record BookingActivitySignal(String trainId, String eventType, Instant observedAt) {
    }

    private final Map<String, DelaySignal> latestDelayByTrain = new ConcurrentHashMap<>();
    private final Map<String, BookingActivitySignal> latestActivityByTrain = new ConcurrentHashMap<>();

    public void recordDelay(String trainNumber, int delayMinutes) {
        if (trainNumber == null) {
            return;
        }
        latestDelayByTrain.put(trainNumber, new DelaySignal(trainNumber, delayMinutes, Instant.now()));
    }

    public void recordBookingActivity(String trainId, String eventType) {
        if (trainId == null) {
            return;
        }
        latestActivityByTrain.put(trainId, new BookingActivitySignal(trainId, eventType, Instant.now()));
    }

    public Optional<DelaySignal> latestDelay(String trainNumber) {
        return Optional.ofNullable(latestDelayByTrain.get(trainNumber));
    }

    public Optional<BookingActivitySignal> latestActivity(String trainId) {
        return Optional.ofNullable(latestActivityByTrain.get(trainId));
    }
}
