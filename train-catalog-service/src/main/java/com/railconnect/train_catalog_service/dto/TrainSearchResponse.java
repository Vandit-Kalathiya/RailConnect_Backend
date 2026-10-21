package com.railconnect.train_catalog_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrainSearchResponse {
    private String trainId;
    private String trainNumber;
    private String trainName;
    private String trainType;
    private String originStationCode;
    private String destinationStationCode;
    private String departureTime;
    private String arrivalTime;
    private int durationMinutes;
    private LocalDate travelDate;
    private List<AvailabilityResponse> classAvailabilities;
    private boolean departed;

    @Builder.Default
    private boolean bookable = true;

    @Builder.Default
    private String departureStatus = "ON_TIME";

    private Long minutesUntilDeparture;

    public TrainSearchResponse(String trainId, String trainNumber, String trainName, String trainType, String originStationCode, String destinationStationCode, String departureTime, String arrivalTime, int durationMinutes, LocalDate travelDate, List<AvailabilityResponse> classAvailabilities) {
        this(trainId, trainNumber, trainName, trainType, originStationCode, destinationStationCode, departureTime, arrivalTime, durationMinutes, travelDate, classAvailabilities, false, true, "ON_TIME", null);
    }
}
