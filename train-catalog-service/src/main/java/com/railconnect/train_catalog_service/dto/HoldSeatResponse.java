package com.railconnect.train_catalog_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HoldSeatResponse {
    private String holdReference;
    private String trainId;
    private LocalDate travelDate;
    private String travelClass;
    private String allocationType; // "CONFIRMED", "RAC", "WAITLIST"
    private List<String> allocatedSeats;
    private int waitlistPosition;
    private Instant expiresAt;
    private long holdDurationSeconds;
}
