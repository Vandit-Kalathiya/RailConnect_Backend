package com.railconnect.train_catalog_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WaitlistStatusResponse {
    private String pnr;
    private String trainId;
    private LocalDate travelDate;
    private String travelClass;
    private List<PassengerWaitlistStatus> passengers;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PassengerWaitlistStatus {
        private String passengerId;
        private String passengerName;
        private String entryType;
        private int currentPosition;
        private String status;
    }
}
