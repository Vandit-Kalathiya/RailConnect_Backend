package com.railconnect.simulation_service.passenger.inventory;

import com.railconnect.simulation_service.domain.train.CoachType;

import java.util.List;
import java.util.UUID;

public record CoachInventoryDto(
        UUID coachId,
        String coachNumber,
        CoachType coachType,
        int totalSeats,
        int availableSeats,
        int reservedSeats,
        List<SeatStatusDto> seats
) {}
