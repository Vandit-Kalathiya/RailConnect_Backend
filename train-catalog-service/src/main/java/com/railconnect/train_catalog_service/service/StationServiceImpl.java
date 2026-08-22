package com.railconnect.train_catalog_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.train_catalog_service.dto.StationDto;
import com.railconnect.train_catalog_service.entity.Station;
import com.railconnect.train_catalog_service.repository.StationRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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

    @Override
    @Transactional
    @CacheEvict(value = "stations", allEntries = true)
    public StationDto createOrUpdateStation(StationDto dto) {
        if (dto == null || dto.getCode() == null) {
            throw new IllegalArgumentException("Station code is required");
        }

        Optional<Station> existing = stationRepository.findByCode(dto.getCode());
        Station station;
        if (existing.isPresent()) {
            station = existing.get();
            station.setName(dto.getName() != null ? dto.getName() : station.getName());
            station.setCity(dto.getCity() != null ? dto.getCity() : station.getCity());
            station.setState(dto.getState() != null ? dto.getState() : station.getState());
            station.setZone(dto.getZone() != null ? dto.getZone() : station.getZone());
        } else {
            station = new Station(
                    dto.getId(),
                    dto.getCode(),
                    dto.getName(),
                    dto.getCity(),
                    dto.getState() != null ? dto.getState() : "WR",
                    dto.getZone() != null ? dto.getZone() : "Western"
            );
        }

        Station saved = stationRepository.save(station);
        return mapToDto(saved);
    }

    @Override
    @Transactional
    @CacheEvict(value = "stations", allEntries = true)
    public List<StationDto> saveStationsBatch(List<StationDto> dtos) {
        if (dtos == null || dtos.isEmpty()) {
            return List.of();
        }

        List<StationDto> result = new ArrayList<>(dtos.size());
        for (StationDto dto : dtos) {
            result.add(createOrUpdateStation(dto));
        }
        return result;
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
