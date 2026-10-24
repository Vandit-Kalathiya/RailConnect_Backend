package com.railconnect.simulation_service.client;

import com.railconnect.common.dto.ApiResponse;
import com.railconnect.simulation_service.client.dto.CoachCatalogDto;
import com.railconnect.simulation_service.client.dto.ScheduleCatalogDto;
import com.railconnect.simulation_service.client.dto.StationCatalogDto;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

@FeignClient(name = "train-catalog-service", url = "${railconnect.catalog-service.url:http://localhost:4002}")
public interface TrainCatalogClient {

    @GetMapping("/api/v1/stations")
    ApiResponse<List<StationCatalogDto>> getAllStations();

    @GetMapping("/api/v1/stations/{code}")
    ApiResponse<StationCatalogDto> getStationByCode(@PathVariable("code") String code);

    @GetMapping("/api/v1/trains/all")
    ApiResponse<List<TrainCatalogDto>> getAllTrains();

    @GetMapping("/api/v1/trains/{id}")
    ApiResponse<TrainCatalogDto> getTrainById(@PathVariable("id") String id);

    @GetMapping("/api/v1/trains/number/{trainNumber}")
    ApiResponse<TrainCatalogDto> getTrainByNumber(@PathVariable("trainNumber") String trainNumber);

    @GetMapping("/api/v1/trains/{id}/schedule")
    ApiResponse<List<ScheduleCatalogDto>> getTrainSchedule(@PathVariable("id") String id);

    @GetMapping("/api/v1/trains/{id}/coaches")
    ApiResponse<List<CoachCatalogDto>> getTrainCoaches(@PathVariable("id") String id);

    @PostMapping("/api/v1/trains/{id}/schedules")
    ApiResponse<List<ScheduleCatalogDto>> saveTrainSchedules(
            @PathVariable("id") String id,
            @RequestBody List<ScheduleCatalogDto> schedules);
}
