package com.railconnect.simulation_service.client;

import com.railconnect.common.dto.ApiResponse;
import com.railconnect.simulation_service.client.dto.CoachCatalogDto;
import com.railconnect.simulation_service.client.dto.ScheduleCatalogDto;
import com.railconnect.simulation_service.client.dto.StationCatalogDto;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class MasterCatalogService {

    private final TrainCatalogClient trainCatalogClient;

    private final Map<String, StationCatalogDto> stationCodeCache = new ConcurrentHashMap<>();
    private final Map<String, TrainCatalogDto> trainNumberCache = new ConcurrentHashMap<>();

    public List<StationCatalogDto> getAllStations() {
        try {
            ApiResponse<List<StationCatalogDto>> response = trainCatalogClient.getAllStations();
            if (response != null && response.getData() != null) {
                response.getData().forEach(s -> stationCodeCache.put(s.getCode().toUpperCase(), s));
                return response.getData();
            }
        } catch (Exception e) {
            log.warn("Could not fetch stations from train-catalog-service (falling back to cache): {}", e.getMessage());
        }
        return List.copyOf(stationCodeCache.values());
    }

    public StationCatalogDto getStationByCode(String code) {
        if (code == null) return null;
        String upper = code.toUpperCase();
        if (stationCodeCache.containsKey(upper)) {
            return stationCodeCache.get(upper);
        }
        try {
            ApiResponse<StationCatalogDto> response = trainCatalogClient.getStationByCode(upper);
            if (response != null && response.getData() != null) {
                stationCodeCache.put(upper, response.getData());
                return response.getData();
            }
        } catch (Exception e) {
            log.warn("Could not fetch station {} from train-catalog-service: {}", code, e.getMessage());
        }
        return null;
    }

    public List<TrainCatalogDto> getAllTrains() {
        try {
            ApiResponse<List<TrainCatalogDto>> response = trainCatalogClient.getAllTrains();
            if (response != null && response.getData() != null) {
                response.getData().forEach(t -> trainNumberCache.put(t.getTrainNumber(), t));
                return response.getData();
            }
        } catch (Exception e) {
            log.warn("Could not fetch trains from train-catalog-service (falling back to cache): {}", e.getMessage());
        }
        return List.copyOf(trainNumberCache.values());
    }

    public TrainCatalogDto getTrainByNumber(String trainNumber) {
        if (trainNumber == null) return null;
        if (trainNumberCache.containsKey(trainNumber)) {
            return trainNumberCache.get(trainNumber);
        }
        try {
            ApiResponse<TrainCatalogDto> response = trainCatalogClient.getTrainByNumber(trainNumber);
            if (response != null && response.getData() != null) {
                trainNumberCache.put(trainNumber, response.getData());
                return response.getData();
            }
        } catch (Exception e) {
            log.warn("Could not fetch train {} from train-catalog-service: {}", trainNumber, e.getMessage());
        }
        return null;
    }

    public TrainCatalogDto getTrainById(String id) {
        try {
            ApiResponse<TrainCatalogDto> response = trainCatalogClient.getTrainById(id);
            if (response != null && response.getData() != null) {
                TrainCatalogDto train = response.getData();
                trainNumberCache.put(train.getTrainNumber(), train);
                return train;
            }
        } catch (Exception e) {
            log.warn("Could not fetch train ID {} from train-catalog-service: {}", id, e.getMessage());
        }
        return null;
    }

    public List<ScheduleCatalogDto> getTrainSchedule(String trainId) {
        try {
            ApiResponse<List<ScheduleCatalogDto>> response = trainCatalogClient.getTrainSchedule(trainId);
            if (response != null && response.getData() != null) {
                return response.getData();
            }
        } catch (Exception e) {
            log.warn("Could not fetch schedule for train {} from train-catalog-service: {}", trainId, e.getMessage());
        }
        return Collections.emptyList();
    }

    public List<CoachCatalogDto> getTrainCoaches(String trainId) {
        try {
            ApiResponse<List<CoachCatalogDto>> response = trainCatalogClient.getTrainCoaches(trainId);
            if (response != null && response.getData() != null) {
                return response.getData();
            }
        } catch (Exception e) {
            log.warn("Could not fetch coaches for train {} from train-catalog-service: {}", trainId, e.getMessage());
        }
        return Collections.emptyList();
    }

    public void syncDepartureTimeOverride(String trainId, String newDepartureTime) {
        if (trainId == null || newDepartureTime == null || newDepartureTime.isBlank()) return;
        try {
            List<ScheduleCatalogDto> schedules = getTrainSchedule(trainId);
            if (schedules == null || schedules.isEmpty()) return;

            ScheduleCatalogDto firstStop = schedules.get(0);
            if (firstStop.getDepartureTime() == null || firstStop.getDepartureTime().isBlank()) return;

            LocalTime oldDep = LocalTime.parse(firstStop.getDepartureTime().substring(0, 5));
            LocalTime newDep = LocalTime.parse(newDepartureTime.substring(0, 5));
            long diffMinutes = Duration.between(oldDep, newDep).toMinutes();

            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm");
            List<ScheduleCatalogDto> updatedList = new ArrayList<>();
            for (ScheduleCatalogDto s : schedules) {
                String updatedArr = s.getArrivalTime();
                String updatedDep = s.getDepartureTime();
                if (updatedArr != null && !updatedArr.isBlank()) {
                    LocalTime arr = LocalTime.parse(updatedArr.substring(0, 5)).plusMinutes(diffMinutes);
                    updatedArr = arr.format(fmt);
                }
                if (updatedDep != null && !updatedDep.isBlank()) {
                    LocalTime dep = LocalTime.parse(updatedDep.substring(0, 5)).plusMinutes(diffMinutes);
                    updatedDep = dep.format(fmt);
                }
                updatedList.add(ScheduleCatalogDto.builder()
                        .stationCode(s.getStationCode())
                        .stopNumber(s.getStopNumber())
                        .arrivalTime(updatedArr)
                        .departureTime(updatedDep)
                        .distanceKm(s.getDistanceKm())
                        .dayNumber(s.getDayNumber())
                        .build());
            }
            trainCatalogClient.saveTrainSchedules(trainId, updatedList);
            refreshCaches();
            log.info("Successfully synchronized overridden departure time {} (diff {} mins) to catalog train {}",
                    newDepartureTime, diffMinutes, trainId);
        } catch (Exception e) {
            log.warn("Failed to synchronize schedule departure to train-catalog: {}", e.getMessage());
        }
    }

    public void evictAllCaches() {
        stationCodeCache.clear();
        trainNumberCache.clear();
        log.info("Evicted all master catalog local caches in simulation-service");
    }

    public void refreshCaches() {
        evictAllCaches();
        getAllStations();
        getAllTrains();
        log.info("Refreshed master catalog caches: {} stations, {} trains cached",
                stationCodeCache.size(), trainNumberCache.size());
    }
}
