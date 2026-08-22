package com.railconnect.train_catalog_service.service;

import com.railconnect.train_catalog_service.dto.StationDto;

import java.util.List;

public interface StationService {
    List<StationDto> getAllStations();
    StationDto getStationByCode(String code);
    List<StationDto> searchStationsByCity(String city);
    StationDto createOrUpdateStation(StationDto dto);
    List<StationDto> saveStationsBatch(List<StationDto> dtos);
}
