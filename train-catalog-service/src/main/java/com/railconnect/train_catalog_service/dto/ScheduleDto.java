package com.railconnect.train_catalog_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScheduleDto {
    private String id;
    private String stationCode;
    private int stopNumber;
    private String arrivalTime;
    private String departureTime;
    private int distanceKm;
    private int dayNumber;
}
