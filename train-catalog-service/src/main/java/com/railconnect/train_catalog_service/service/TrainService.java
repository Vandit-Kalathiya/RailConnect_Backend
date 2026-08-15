package com.railconnect.train_catalog_service.service;

import com.railconnect.train_catalog_service.dto.ScheduleDto;
import com.railconnect.train_catalog_service.dto.TrainDto;
import com.railconnect.train_catalog_service.dto.TrainSearchResponse;

import java.time.LocalDate;
import java.util.List;

public interface TrainService {
    List<TrainSearchResponse> searchTrains(String origin, String destination, LocalDate travelDate);
    TrainDto getTrainById(String id);
    TrainDto getTrainByNumber(String trainNumber);
    List<ScheduleDto> getTrainSchedule(String trainId);
}
