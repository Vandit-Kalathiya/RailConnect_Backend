package com.railconnect.simulation_service.passenger.inventory;

import com.railconnect.simulation_service.domain.train.BerthType;
import com.railconnect.simulation_service.domain.train.SeatStatus;

import java.util.UUID;

public record SeatStatusDto(
        UUID seatId,
        String seatNumber,
        BerthType berthType,
        SeatStatus status
) {}
