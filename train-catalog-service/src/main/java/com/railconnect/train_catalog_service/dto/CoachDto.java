package com.railconnect.train_catalog_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CoachDto {
    private String id;
    private String trainId;
    private String coachNumber;
    private String travelClass;
    private int totalSeats;
}
