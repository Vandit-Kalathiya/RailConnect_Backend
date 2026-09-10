package com.railconnect.train_catalog_service.allocation.inventory;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.availability.SeatSegmentOccupancy;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PreferenceStrength;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class InventoryImpactEvaluator {

    private final AllocationProperties properties;

    public InventoryImpactEvaluator(AllocationProperties properties) {
        this.properties = properties;
    }

    public double futureValuePenalty(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        ScarcityProfile scarcity = computeScarcityProfile(candidate.coachNumber(), snapshot);

        boolean passengerStronglyNeedsBerth = false;
        if (passenger != null && passenger.preferences() != null) {
            BerthTypePreference pref = passenger.preferences().berthType();
            PreferenceStrength strength = passenger.preferences().berthStrength();
            if (pref != null && pref != BerthTypePreference.NO_PREFERENCE &&
                (strength == PreferenceStrength.STRONG || strength == PreferenceStrength.HARD)) {
                if (pref.name().equalsIgnoreCase(candidate.berthType())) {
                    passengerStronglyNeedsBerth = true;
                }
            }
        }

        if (scarcity.isScarce(candidate.berthType()) && !passengerStronglyNeedsBerth) {
            return properties.getScarcityPreservationPenalty();
        }

        return 0.0;
    }

    public ScarcityProfile computeScarcityProfile(String coachNumber, AvailabilitySnapshot snapshot) {
        List<String> coachSeats = snapshot.seatsByCoach().get(coachNumber);
        Map<String, Integer> remaining = new HashMap<>();
        Map<String, Integer> total = new HashMap<>();

        if (coachSeats != null) {
            for (String seatId : coachSeats) {
                SeatSegmentOccupancy occ = snapshot.occupancyBySeat().get(seatId);
                if (occ != null) {
                    String bType = occ.berthType();
                    total.put(bType, total.getOrDefault(bType, 0) + 1);
                    if (occ.occupiedSegments().isEmpty()) {
                        remaining.put(bType, remaining.getOrDefault(bType, 0) + 1);
                    }
                }
            }
        }

        return new ScarcityProfile(coachNumber, remaining, total);
    }
}
