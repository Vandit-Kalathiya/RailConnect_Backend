package com.railconnect.booking_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingPassengerDto {
    private String id;
    private String fullName;
    private int age;
    private String gender;
    private String berthPreference;
    private String allocatedSeat;
    private String status;
}
