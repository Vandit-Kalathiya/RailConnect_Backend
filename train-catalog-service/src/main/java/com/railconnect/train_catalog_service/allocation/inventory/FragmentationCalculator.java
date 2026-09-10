package com.railconnect.train_catalog_service.allocation.inventory;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.availability.SeatSegmentOccupancy;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

@Component
public class FragmentationCalculator {

    private final AllocationProperties properties;

    public FragmentationCalculator(AllocationProperties properties) {
        this.properties = properties;
    }

    public double penaltyFor(SeatCandidate candidate, AvailabilitySnapshot snapshot) {
        List<String> coachSeats = snapshot.seatsByCoach().get(candidate.coachNumber());
        if (coachSeats == null || coachSeats.isEmpty()) {
            return 0.0;
        }

        // Build coach seat occupancy bitset
        BitSet coachOccupied = new BitSet();
        for (String seatId : coachSeats) {
            SeatSegmentOccupancy occ = snapshot.occupancyBySeat().get(seatId);
            if (occ != null) {
                if (occ.seatId().equals(candidate.seatId()) || !occ.occupiedSegments().isEmpty()) {
                    coachOccupied.set(occ.seatNumber());
                }
            }
        }

        List<Integer> freeRuns = computeContiguousFreeRuns(coachOccupied, coachSeats.size());
        int largestRun = freeRuns.stream().mapToInt(Integer::intValue).max().orElse(0);
        long fragmentCount = freeRuns.stream().filter(len -> len < properties.getMinUsefulRunLength()).count();

        double penalty = (fragmentCount * properties.getFragmentPenaltyWeight())
            - (largestRun * properties.getContiguityBonusWeight());

        return Math.max(0.0, penalty);
    }

    private List<Integer> computeContiguousFreeRuns(BitSet occupied, int totalSeats) {
        List<Integer> runs = new ArrayList<>();
        int currentRun = 0;
        for (int i = 1; i <= totalSeats; i++) {
            if (!occupied.get(i)) {
                currentRun++;
            } else {
                if (currentRun > 0) {
                    runs.add(currentRun);
                    currentRun = 0;
                }
            }
        }
        if (currentRun > 0) {
            runs.add(currentRun);
        }
        return runs;
    }
}
