package com.railconnect.train_catalog_service.dto;

import jakarta.validation.constraints.NotBlank;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmSeatRequest {

    @NotBlank(message = "Hold reference is required")
    private String holdReference;

    @NotBlank(message = "PNR is required")
    private String pnr;

    private List<PassengerInfo> passengers;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PassengerInfo {
        private String passengerId;
        private String passengerName;
    }
}
