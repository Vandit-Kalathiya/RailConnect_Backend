package com.railconnect.booking_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PnrStatusResponse {
    private String pnr;
    private String trainNumber;
    private String trainName;
    private String originStationCode;
    private String destinationStationCode;
    private LocalDate travelDate;
    private String travelClass;
    private String quota;
    private BigDecimal totalFare;
    private String bookingStatus;
    private List<BookingPassengerDto> passengers;
    private Instant bookedAt;
}
