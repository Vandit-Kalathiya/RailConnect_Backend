package com.railconnect.insight_service.ai.tools;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.insight_service.ai.config.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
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
        return getPnrStatus(pnr, null);
    }

    /**
     * Looks up a PNR on behalf of {@code callerUserId}.
     * <p>
     * The caller identity is forwarded as {@code X-User-Id} so booking-service can enforce
     * ownership. Booking-service is only reachable through the API gateway in normal operation,
     * so this preserves the platform's trusted-header contract rather than inventing a second
     * authorization mechanism.
     */
    public Optional<PnrStatus> getPnrStatus(String pnr, String callerUserId) {
        try {
            var spec = restClient.get().uri("/api/v1/bookings/pnr/{pnr}", pnr);
            if (callerUserId != null && !callerUserId.isBlank()) {
                spec = spec.header(SecurityConstants.USER_ID_HEADER, callerUserId);
            }
            RemoteEnvelope<PnrStatus> envelope = spec.retrieve()
                    .body(new ParameterizedTypeReference<RemoteEnvelope<PnrStatus>>() {
                    });
            return envelope != null && envelope.success() ? Optional.ofNullable(envelope.data()) : Optional.empty();
        } catch (Exception ex) {
            log.warn("booking-service PNR lookup failed for '{}': {}", pnr, ex.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Lists the caller's own bookings.
     * <p>
     * The caller identity is forwarded as {@code X-User-Id}, so booking-service performs the
     * ownership scoping. This service never asks for "all bookings and filters afterwards": that
     * would mean holding other passengers' data in memory, where a bug could expose it.
     */
    public Optional<List<JourneySummary>> getJourneysForUser(String callerUserId, int page, int size) {
        if (callerUserId == null || callerUserId.isBlank()) {
            // Without an identity there is no owner to scope by, so there is nothing safe to fetch.
            return Optional.empty();
        }
        try {
            RemoteEnvelope<PageEnvelope<JourneySummary>> envelope = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/v1/bookings/my")
                            .queryParam("page", page)
                            .queryParam("size", size)
                            .build())
                    .header(SecurityConstants.USER_ID_HEADER, callerUserId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<RemoteEnvelope<PageEnvelope<JourneySummary>>>() {
                    });

            if (envelope == null || !envelope.success() || envelope.data() == null
                    || envelope.data().content() == null) {
                return Optional.of(List.of());
            }
            return Optional.of(envelope.data().content());
        } catch (Exception ex) {
            log.warn("booking-service journey list failed for caller '{}': {}", callerUserId, ex.getMessage());
            return Optional.empty();
        }
    }

    /** The subset of a booking needed to identify a journey. Deliberately omits PNR and fare. */
    public record JourneySummary(String id, String trainNumber, String trainName,
                                 String originStationCode, String destinationStationCode,
                                 String travelDate, String travelClass, String status) {
    }

    /** booking-service's paged envelope. */
    public record PageEnvelope<T>(List<T> content, int page, int size, long totalElements) {
    }
}
