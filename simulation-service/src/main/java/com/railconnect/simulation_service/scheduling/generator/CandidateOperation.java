package com.railconnect.simulation_service.scheduling.generator;

import com.railconnect.simulation_service.client.dto.TrainCatalogDto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record CandidateOperation(
        TrainCatalogDto train,
        LocalDate journeyDate,
        UUID simulationId,
        int priority,
        LocalTime baseDepartureTime
) {
    public CandidateOperation {
        if (train == null || journeyDate == null || simulationId == null) {
            throw new IllegalArgumentException("Train, journeyDate, and simulationId must not be null");
        }
        if (baseDepartureTime == null) {
            baseDepartureTime = LocalTime.of(6, 0); // default departure 06:00
        }
    }

    public String trainId() {
        return train.getId();
    }

    public String trainNumber() {
        return train.getTrainNumber();
    }
}
