package com.railconnect.train_catalog_service.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateFullTrainRequest {

    @NotBlank(message = "Train number is required")
    private String trainNumber;

    @NotBlank(message = "Train name is required")
    private String trainName;

    @NotBlank(message = "Train type is required (e.g., VANDE_BHARAT, RAJDHANI, SHATABDI, SUPERFAST, EXPRESS)")
    private String trainType;

    @NotBlank(message = "Source station code is required")
    private String sourceStationCode;

    @NotBlank(message = "Destination station code is required")
    private String destinationStationCode;

    @Builder.Default
    private String runsOnDays = "MON,TUE,WED,THU,FRI,SAT,SUN";

    @Builder.Default
    private boolean active = true;

    // Rake configuration: provide either a standard template or custom coaches
    private String rakeTemplate;
    private List<CoachDto> coaches;

    // Full Route & Timetable schedule stops
    private List<ScheduleDto> schedules;

    // Rolling booking inventory generation
    @Builder.Default
    private int inventoryDays = 30;

    // Optional automated return train pair generation
    @Builder.Default
    private boolean createReturnTrain = false;
    private String returnTrainNumber;
    private String returnTrainName;
    private String returnDepartureTime; // e.g. "15:00"
    private String returnRunsOnDays;
}
