package com.railconnect.train_catalog_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.train_catalog_service.dto.AvailabilityResponse;
import com.railconnect.train_catalog_service.dto.ScheduleDto;
import com.railconnect.train_catalog_service.dto.TrainDto;
import com.railconnect.train_catalog_service.dto.TrainSearchResponse;
import com.railconnect.train_catalog_service.entity.Coach;
import com.railconnect.train_catalog_service.entity.Schedule;
import com.railconnect.train_catalog_service.entity.Train;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.ScheduleRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TrainServiceImpl implements TrainService {

    private final TrainRepository trainRepository;
    private final ScheduleRepository scheduleRepository;
    private final CoachRepository coachRepository;
    private final InventoryService inventoryService;

    public TrainServiceImpl(TrainRepository trainRepository,
                            ScheduleRepository scheduleRepository,
                            CoachRepository coachRepository,
                            InventoryService inventoryService) {
        this.trainRepository = trainRepository;
        this.scheduleRepository = scheduleRepository;
        this.coachRepository = coachRepository;
        this.inventoryService = inventoryService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TrainSearchResponse> searchTrains(String origin, String destination, LocalDate travelDate) {
        List<Train> trains = trainRepository.findTrainsBetweenStations(origin, destination);
        List<TrainSearchResponse> results = new ArrayList<>();

        for (Train train : trains) {
            List<Schedule> schedules = scheduleRepository.findByTrainIdOrderByStopNumberAsc(train.getId());
            Schedule originSchedule = schedules.stream()
                    .filter(s -> s.getStationCode().equalsIgnoreCase(origin))
                    .findFirst().orElse(null);
            Schedule destSchedule = schedules.stream()
                    .filter(s -> s.getStationCode().equalsIgnoreCase(destination))
                    .findFirst().orElse(null);

            if (originSchedule != null && destSchedule != null && originSchedule.getStopNumber() < destSchedule.getStopNumber()) {
                List<Coach> coaches = coachRepository.findByTrainId(train.getId());
                Set<String> travelClasses = coaches.stream()
                        .map(Coach::getTravelClass)
                        .collect(Collectors.toSet());

                List<AvailabilityResponse> classAvailabilities = new ArrayList<>();
                for (String travelClass : travelClasses) {
                    AvailabilityResponse availability = inventoryService.checkAvailability(train.getId(), travelDate, travelClass);
                    classAvailabilities.add(availability);
                }

                TrainSearchResponse searchResponse = new TrainSearchResponse(
                        train.getId(),
                        train.getTrainNumber(),
                        train.getTrainName(),
                        train.getTrainType(),
                        origin,
                        destination,
                        originSchedule.getDepartureTime(),
                        destSchedule.getArrivalTime(),
                        Math.max(0, (destSchedule.getDistanceKm() - originSchedule.getDistanceKm())),
                        travelDate,
                        classAvailabilities
                );
                results.add(searchResponse);
            }
        }
        return results;
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "trains", key = "#id")
    public TrainDto getTrainById(String id) {
        Train train = trainRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Train", "id", id));
        return mapToDto(train);
    }

    @Override
    @Transactional(readOnly = true)
    public TrainDto getTrainByNumber(String trainNumber) {
        Train train = trainRepository.findByTrainNumber(trainNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Train", "trainNumber", trainNumber));
        return mapToDto(train);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "train_schedules", key = "#trainId")
    public List<ScheduleDto> getTrainSchedule(String trainId) {
        if (!trainRepository.existsById(trainId)) {
            throw new ResourceNotFoundException("Train", "id", trainId);
        }
        return scheduleRepository.findByTrainIdOrderByStopNumberAsc(trainId).stream()
                .map(this::mapScheduleToDto)
                .collect(Collectors.toList());
    }

    private TrainDto mapToDto(Train train) {
        List<ScheduleDto> schedules = scheduleRepository.findByTrainIdOrderByStopNumberAsc(train.getId()).stream()
                .map(this::mapScheduleToDto)
                .collect(Collectors.toList());

        return new TrainDto(
                train.getId(),
                train.getTrainNumber(),
                train.getTrainName(),
                train.getTrainType(),
                train.getSourceStationCode(),
                train.getDestinationStationCode(),
                train.getRunsOnDays(),
                train.isActive(),
                schedules
        );
    }

    private ScheduleDto mapScheduleToDto(Schedule schedule) {
        return new ScheduleDto(
                schedule.getId(),
                schedule.getStationCode(),
                schedule.getStopNumber(),
                schedule.getArrivalTime(),
                schedule.getDepartureTime(),
                schedule.getDistanceKm(),
                schedule.getDayNumber()
        );
    }
}
