package com.railconnect.insight_service.ai.tools;

import com.railconnect.insight_service.ai.config.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

/**
 * Thin, read-only REST client for the sibling {@code train-catalog-service}. Used exclusively
 * by AI tool-calling ({@link RailwayTools}) so the LLM reasons over real schedule/availability
 * data instead of inventing it.
 */
@Component
public class CatalogServiceClient {

    private static final Logger log = LoggerFactory.getLogger(CatalogServiceClient.class);

    public record TrainSearchResult(String trainId, String trainNumber, String trainName, String trainType,
                                     String originStationCode, String destinationStationCode,
                                     String departureTime, String arrivalTime, Integer durationMinutes,
                                     List<AvailabilityInfo> classAvailabilities) {
    }

    public record AvailabilityInfo(String trainId, String travelClass, String status,
                                    Integer availableCount, Integer racCount, Integer waitlistCount) {
    }

    public record StationInfo(String code, String name, String city, String state, String zone) {
    }

    public record TrainInfo(String id, String trainNumber, String trainName, String trainType,
                             String sourceStationCode, String destinationStationCode) {
    }

    private record RemoteEnvelope<T>(boolean success, String message, T data) {
    }

    private final RestClient restClient;

    public CatalogServiceClient(AiProperties aiProperties) {
        this.restClient = RestClient.builder()
                .baseUrl(aiProperties.getClients().getTrainCatalogServiceUrl())
                .build();
    }

    public Optional<List<TrainSearchResult>> searchTrains(String origin, String destination, String travelDate) {
        return get("/api/v1/trains?origin={o}&destination={d}&travelDate={t}",
                new ParameterizedTypeReference<RemoteEnvelope<List<TrainSearchResult>>>() {
                }, origin, destination, travelDate);
    }

    public Optional<AvailabilityInfo> getAvailability(String trainId, String travelDate, String travelClass) {
        return get("/api/v1/availability?trainId={id}&travelDate={d}&travelClass={c}",
                new ParameterizedTypeReference<RemoteEnvelope<AvailabilityInfo>>() {
                }, trainId, travelDate, travelClass);
    }

    public Optional<StationInfo> getStation(String stationCode) {
        return get("/api/v1/stations/{code}",
                new ParameterizedTypeReference<RemoteEnvelope<StationInfo>>() {
                }, stationCode);
    }

    public Optional<List<StationInfo>> searchStationsByCity(String city) {
        return get("/api/v1/stations?city={city}",
                new ParameterizedTypeReference<RemoteEnvelope<List<StationInfo>>>() {
                }, city);
    }

    public Optional<TrainInfo> getTrainByNumber(String trainNumber) {
        return get("/api/v1/trains/number/{trainNumber}",
                new ParameterizedTypeReference<RemoteEnvelope<TrainInfo>>() {
                }, trainNumber);
    }

    private <T> Optional<T> get(String uri, ParameterizedTypeReference<RemoteEnvelope<T>> type, Object... uriVars) {
        try {
            RemoteEnvelope<T> envelope = restClient.get().uri(uri, uriVars).retrieve().body(type);
            return envelope != null && envelope.success() ? Optional.ofNullable(envelope.data()) : Optional.empty();
        } catch (Exception ex) {
            log.warn("train-catalog-service call failed for '{}': {}", uri, ex.getMessage());
            return Optional.empty();
        }
    }
}
