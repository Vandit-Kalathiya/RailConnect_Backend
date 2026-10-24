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
public class BookingDto {
    private String id;
    private String pnr;
    private String userId;
    private String trainId;
    private String trainNumber;
    private String trainName;
    private String originStationCode;
    private String destinationStationCode;
    private LocalDate travelDate;
    private String departureTime;
    private String travelClass;
    private String quota;
    private BigDecimal totalFare;
    private String status;
    private String holdReference;
    private List<BookingPassengerDto> passengers;
    private Instant createdAt;
    private Instant updatedAt;

    public BookingDto(String id, String pnr, String userId, String trainId, String trainNumber, String trainName,
                      String originStationCode, String destinationStationCode, LocalDate travelDate,
                      String travelClass, String quota, BigDecimal totalFare, String status,
                      String holdReference, List<BookingPassengerDto> passengers,
                      Instant createdAt, Instant updatedAt) {
        this(id, pnr, userId, trainId, trainNumber, trainName, originStationCode, destinationStationCode,
             travelDate, null, travelClass, quota, totalFare, status, holdReference, passengers, createdAt, updatedAt);
    }
}
