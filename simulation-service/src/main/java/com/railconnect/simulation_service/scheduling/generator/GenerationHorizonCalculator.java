package com.railconnect.simulation_service.scheduling.generator;

import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class GenerationHorizonCalculator {

    public DateRange calculateHorizon(LocalDate today, int horizonDays) {
        if (today == null) {
            today = LocalDate.now();
        }
        if (horizonDays <= 0) {
            horizonDays = 30; // default 30 days
        }
        return new DateRange(today, today.plusDays(horizonDays - 1));
    }
}
