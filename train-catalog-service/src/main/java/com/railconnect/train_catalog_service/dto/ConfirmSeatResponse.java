package com.railconnect.train_catalog_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmSeatResponse {
    private String pnr;
    private String trainId;
    private String travelClass;
    private String status; // "CONFIRMED", "RAC", "WAITLIST"
    private List<String> confirmedSeats;
    private int waitlistPosition;
}
