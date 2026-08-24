package com.railconnect.insight_service.ai.tools;

import com.railconnect.insight_service.ai.config.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Thin, read-only REST client for the sibling {@code booking-service}, used exclusively by
 * AI tool-calling ({@link RailwayTools}) to ground PNR-status answers in real booking data.
 */
@Component
public class BookingServiceClient {

    private static final Logger log = LoggerFactory.getLogger(BookingServiceClient.class);

    public record PnrStatus(String pnr, String trainNumber, String trainName, String originStationCode,
                             String destinationStationCode, String travelDate, String travelClass,
                             String quota, BigDecimal totalFare, String bookingStatus) {
    }

    private record RemoteEnvelope<T>(boolean success, String message, T data) {
    }

    private final RestClient restClient;

    public BookingServiceClient(AiProperties aiProperties) {
        this.restClient = RestClient.builder()
                .baseUrl(aiProperties.getClients().getBookingServiceUrl())
                .build();
    }

    public Optional<PnrStatus> getPnrStatus(String pnr) {
        try {
            RemoteEnvelope<PnrStatus> envelope = restClient.get()
                    .uri("/api/v1/bookings/pnr/{pnr}", pnr)
                    .retrieve()
                    .body(new ParameterizedTypeReference<RemoteEnvelope<PnrStatus>>() {
                    });
            return envelope != null && envelope.success() ? Optional.ofNullable(envelope.data()) : Optional.empty();
        } catch (Exception ex) {
            log.warn("booking-service PNR lookup failed for '{}': {}", pnr, ex.getMessage());
            return Optional.empty();
        }
    }
}
