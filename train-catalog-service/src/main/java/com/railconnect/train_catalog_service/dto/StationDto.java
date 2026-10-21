package com.railconnect.train_catalog_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StationDto {
    private String id;
    private String code;
    private String name;
    private String city;
    private String state;
    private String zone;
}
