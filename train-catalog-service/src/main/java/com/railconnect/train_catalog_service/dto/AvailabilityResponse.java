package com.railconnect.train_catalog_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AvailabilityResponse {
    private String trainId;
    private LocalDate travelDate;
    private String travelClass;
    private String status; // "AVAILABLE", "RAC", "WAITLIST", "REGRET"
    private int availableCount;
    private int racCount;
    private int waitlistCount;
    private int fare;
    private int baseFare;

    public AvailabilityResponse(String trainId, LocalDate travelDate, String travelClass, String status, int availableCount, int racCount, int waitlistCount) {
        this(trainId, travelDate, travelClass, status, availableCount, racCount, waitlistCount, 0);
    }

    public AvailabilityResponse(String trainId, LocalDate travelDate, String travelClass, String status, int availableCount, int racCount, int waitlistCount, int fare) {
        this.trainId = trainId;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.status = status;
        this.availableCount = availableCount;
        this.racCount = racCount;
        this.waitlistCount = waitlistCount;
        this.fare = fare;
        this.baseFare = fare;
    }

    public void setFare(int fare) {
        this.fare = fare;
        if (this.baseFare == 0) {
            this.baseFare = fare;
        }
    }
}
