package com.railconnect.train_catalog_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.train_catalog_service.dto.StationDto;
import com.railconnect.train_catalog_service.entity.Station;
import com.railconnect.train_catalog_service.repository.StationRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class StationServiceImpl implements StationService {

    private final StationRepository stationRepository;

    public StationServiceImpl(StationRepository stationRepository) {
        this.stationRepository = stationRepository;
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "stations")
    public List<StationDto> getAllStations() {
        return stationRepository.findAll().stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "stations", key = "#code")
    public StationDto getStationByCode(String code) {
        Station station = stationRepository.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Station", "code", code));
        return mapToDto(station);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StationDto> searchStationsByCity(String city) {
        return stationRepository.findByCityIgnoreCase(city).stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    private StationDto mapToDto(Station station) {
        return new StationDto(
                station.getId(),
                station.getCode(),
                station.getName(),
                station.getCity(),
                station.getState(),
                station.getZone()
        );
    }
}
