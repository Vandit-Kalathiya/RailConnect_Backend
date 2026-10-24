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
public class RakeTemplateDto {
    private String code;
    private String name;
    private String trainType;
    private String description;
    private int totalCoaches;
    private int totalCapacity;
    private List<String> travelClasses;
    private Map<String, Integer> seatsByClass;
    private List<CoachDto> coaches;
}
