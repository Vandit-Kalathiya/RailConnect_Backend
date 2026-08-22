package com.railconnect.simulation_service.client.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrainCatalogDto {
    private String id;
    private String trainNumber;
    private String trainName;
    private String trainType;
    private String sourceStationCode;
    private String destinationStationCode;
    private String runsOnDays;
    private boolean active;
    private List<ScheduleCatalogDto> schedules;
}
