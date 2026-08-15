package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.PricingPredictionRequest;
import com.railconnect.insight_service.dto.PricingPredictionResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Service
public class PricingPredictionServiceImpl implements PricingPredictionService {

    @Override
    public PricingPredictionResponse predictPrice(PricingPredictionRequest request) {
        BigDecimal baseFare = request.getBaseFare() != null ? request.getBaseFare() : BigDecimal.valueOf(1500.00);
        LocalDate travelDate = request.getTravelDate() != null ? request.getTravelDate() : LocalDate.now().plusDays(7);

        long daysUntilDeparture = Math.max(0, ChronoUnit.DAYS.between(LocalDate.now(), travelDate));
        double multiplier = 1.0;
        String demandLevel;
        String recommendation;

        // Proximity surge
        if (daysUntilDeparture <= 1) {
            multiplier += 0.40;
            demandLevel = "PEAK";
            recommendation = "High surge demand. Book immediately to secure remaining seats.";
        } else if (daysUntilDeparture <= 3) {
            multiplier += 0.25;
            demandLevel = "HIGH";
            recommendation = "Demand is rising quickly as departure approaches.";
        } else if (daysUntilDeparture <= 7) {
            multiplier += 0.10;
            demandLevel = "MEDIUM";
            recommendation = "Normal seasonal booking velocity.";
        } else {
            demandLevel = "LOW";
            recommendation = "Early bird window. Best fares available.";
        }

        // Weekend surge
        DayOfWeek dow = travelDate.getDayOfWeek();
        if (dow == DayOfWeek.FRIDAY || dow == DayOfWeek.SUNDAY) {
            multiplier += 0.15;
        }

        BigDecimal predictedFare = baseFare.multiply(BigDecimal.valueOf(multiplier)).setScale(2, RoundingMode.HALF_UP);

        return new PricingPredictionResponse(
                request.getTrainId(),
                request.getTravelClass(),
                baseFare,
                predictedFare,
                Math.round(multiplier * 100.0) / 100.0,
                demandLevel,
                recommendation
        );
    }
}
