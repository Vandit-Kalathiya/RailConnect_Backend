package com.railconnect.train_catalog_service.allocation.explanation;

import com.railconnect.train_catalog_service.allocation.domain.AllocationQuality;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import org.springframework.stereotype.Component;

@Component
public class QualityClassifier {

    public AllocationQuality classify(PassengerAllocationAssignment assignment) {
        if (assignment == null) {
            return AllocationQuality.FAILED;
        }

        if (!"CONFIRMED".equalsIgnoreCase(assignment.status())) {
            return AllocationQuality.COMPROMISED;
        }

        double score = assignment.score();
        if (score >= 150.0) {
            return AllocationQuality.EXCELLENT;
        } else if (score >= 80.0) {
            return AllocationQuality.GOOD;
        } else if (score >= 30.0) {
            return AllocationQuality.ACCEPTABLE;
        } else {
            return AllocationQuality.COMPROMISED;
        }
    }

    public AllocationQuality overallQuality(AllocationQuality... qualities) {
        if (qualities == null || qualities.length == 0) {
            return AllocationQuality.FAILED;
        }

        boolean hasCompromised = false;
        boolean hasAcceptable = false;
        boolean hasGood = false;

        for (AllocationQuality q : qualities) {
            if (q == AllocationQuality.FAILED || q == AllocationQuality.INFEASIBLE) return q;
            if (q == AllocationQuality.COMPROMISED) hasCompromised = true;
            if (q == AllocationQuality.ACCEPTABLE) hasAcceptable = true;
            if (q == AllocationQuality.GOOD) hasGood = true;
        }

        if (hasCompromised) return AllocationQuality.COMPROMISED;
        if (hasAcceptable) return AllocationQuality.ACCEPTABLE;
        if (hasGood) return AllocationQuality.GOOD;
        return AllocationQuality.EXCELLENT;
    }
}
