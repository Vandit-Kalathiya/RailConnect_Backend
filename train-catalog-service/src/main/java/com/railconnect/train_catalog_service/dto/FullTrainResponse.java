package com.railconnect.train_catalog_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FullTrainResponse {
    private TrainDto train;
    private List<CoachDto> coaches;
    private List<ScheduleDto> schedules;
    private int totalCoaches;
    private int totalCapacity;
    private Map<String, Integer> capacityByClass;
    private int inventoriesGeneratedDays;
    private TrainDto returnTrain;
    private String statusMessage;
}
