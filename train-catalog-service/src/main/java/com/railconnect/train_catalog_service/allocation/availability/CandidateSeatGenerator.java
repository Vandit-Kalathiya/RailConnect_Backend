package com.railconnect.train_catalog_service.allocation.availability;

import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class CandidateSeatGenerator {

    private final AllocationProperties properties;

    public CandidateSeatGenerator(AllocationProperties properties) {
        this.properties = properties;
    }

    public List<SeatCandidate> generate(SeatAllocationRequest request, AvailabilitySnapshot snapshot) {
        List<SeatCandidate> freeCandidates = new ArrayList<>();

        for (SeatSegmentOccupancy occupancy : snapshot.allSeats()) {
            if (!request.requestedClass().equalsIgnoreCase(occupancy.travelClass())) {
                continue;
            }

            if (!occupancy.isFreeFor(request.fromSegmentIndex(), request.toSegmentIndexExclusive())) {
                continue;
            }

            double preScore = computeCheapPreScore(occupancy, request);
            SeatCandidate candidate = new SeatCandidate(
                occupancy.seatId(),
                occupancy.coachNumber(),
                occupancy.coachNumber(),
                occupancy.seatNumber(),
                occupancy.travelClass(),
                occupancy.berthType(),
                occupancy.position(),
                occupancy.isAccessible(),
                occupancy.isNearLavatory(),
                occupancy.deck(),
                preScore
            );
            freeCandidates.add(candidate);
        }

        // Deterministic sort: higher preScore, then stable seatId order
        freeCandidates.sort(
            Comparator.comparingDouble(SeatCandidate::preScore).reversed()
                .thenComparing(SeatCandidate::seatId)
        );

        int limit = properties != null ? properties.getCandidateLimit() : 50;
        if (freeCandidates.size() > limit) {
            return freeCandidates.subList(0, limit);
        }
        return freeCandidates;
    }

    private double computeCheapPreScore(SeatSegmentOccupancy seat, SeatAllocationRequest request) {
        double score = 100.0;

        if (request.preferredCoach() != null && request.preferredCoach().equalsIgnoreCase(seat.coachNumber())) {
            score += 60.0;
        }

        if (seat.isNearLavatory()) {
            score -= 40.0;
        }

        // Check if any passenger in request wants this berth / position
        boolean matchesAnyBerth = false;
        boolean matchesAnyPosition = false;

        for (PassengerAllocationRequest p : request.passengers()) {
            if (p.preferences() == null) continue;

            BerthTypePreference berthPref = p.preferences().berthType();
            if (berthPref != null && berthPref != BerthTypePreference.NO_PREFERENCE) {
                if (berthPref.name().equalsIgnoreCase(seat.berthType())) {
                    matchesAnyBerth = true;
                }
            }

            PositionPreference posPref = p.preferences().position();
            if (posPref != null && posPref != PositionPreference.NO_PREFERENCE) {
                if (posPref.name().equalsIgnoreCase(seat.position())) {
                    matchesAnyPosition = true;
                }
            }
        }

        if (matchesAnyBerth) score += 50.0;
        if (matchesAnyPosition) score += 30.0;

        return score;
    }
}
