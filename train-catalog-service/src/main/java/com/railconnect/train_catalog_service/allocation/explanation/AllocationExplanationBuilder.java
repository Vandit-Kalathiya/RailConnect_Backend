package com.railconnect.train_catalog_service.allocation.explanation;

import com.railconnect.train_catalog_service.allocation.domain.AllocationExplanation;
import com.railconnect.train_catalog_service.allocation.domain.AllocationQuality;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import com.railconnect.train_catalog_service.allocation.domain.PassengerExplanation;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class AllocationExplanationBuilder {

    private final QualityClassifier qualityClassifier;

    public AllocationExplanationBuilder(QualityClassifier qualityClassifier) {
        this.qualityClassifier = qualityClassifier;
    }

    public AllocationExplanation build(GroupAllocationResult proposal) {
        if (proposal == null || proposal.assignments() == null || proposal.assignments().isEmpty()) {
            return new AllocationExplanation(
                List.of(),
                AllocationQuality.FAILED,
                0.0,
                List.of("No seats could be allocated"),
                List.of("Requested capacity unavailable")
            );
        }

        List<PassengerExplanation> perPax = new ArrayList<>();
        List<AllocationQuality> qualities = new ArrayList<>();

        for (PassengerAllocationAssignment a : proposal.assignments()) {
            List<String> reasons = new ArrayList<>();
            List<String> tradeOffs = new ArrayList<>();

            if ("CONFIRMED".equalsIgnoreCase(a.status())) {
                reasons.add("Available for your entire journey segment");

                if (a.scoreBreakdown() != null) {
                    for (Map.Entry<String, Double> entry : a.scoreBreakdown().entrySet()) {
                        if (entry.getValue() > 0) {
                            reasons.add(humanReadableReason(entry.getKey(), a));
                        } else if (entry.getValue() < 0) {
                            tradeOffs.add(humanReadableTradeOff(entry.getKey(), a));
                        }
                    }
                }
            } else if ("RAC".equalsIgnoreCase(a.status())) {
                reasons.add("Assigned RAC queue position " + a.queuePosition());
                tradeOffs.add("Confirmed seat was not available at booking time; eligible for automatic promotion");
            } else if ("WAITLIST".equalsIgnoreCase(a.status())) {
                reasons.add("Assigned Waitlist queue position " + a.queuePosition());
                tradeOffs.add("Class capacity full; waitlisted on single PNR");
            }

            AllocationQuality q = qualityClassifier.classify(a);
            qualities.add(q);

            String seatIdentifier = a.coachNumber() != null ? (a.coachNumber() + "-" + a.seatNumber()) : a.status();
            perPax.add(new PassengerExplanation(a.passengerId(), seatIdentifier, a.score(), q, reasons, tradeOffs, a.status()));
        }

        AllocationQuality overallQ = qualityClassifier.overallQuality(qualities.toArray(new AllocationQuality[0]));
        double cohesionScore = computeCohesionScore(proposal.assignments());

        List<String> overallReasons = new ArrayList<>();
        List<String> overallTradeOffs = new ArrayList<>();

        long confirmedCount = proposal.assignments().stream().filter(a -> "CONFIRMED".equalsIgnoreCase(a.status())).count();
        if (confirmedCount == proposal.assignments().size()) {
            overallReasons.add("All passengers confirmed successfully");
        } else {
            overallReasons.add("%d confirmed, %d in queue".formatted(confirmedCount, proposal.assignments().size() - confirmedCount));
            overallTradeOffs.add("Partial confirmed inventory — queue positions assigned under same booking");
        }

        return new AllocationExplanation(perPax, overallQ, cohesionScore, overallReasons, overallTradeOffs);
    }

    private String humanReadableReason(String strategyKey, PassengerAllocationAssignment assignment) {
        return switch (strategyKey) {
            case "BerthPreference" -> "Matches declared berth preference (" + assignment.berthType() + ")";
            case "PositionPreference" -> "Matches position preference (" + assignment.position() + ")";
            case "CoachPreference" -> "Seated in preferred coach (" + assignment.coachNumber() + ")";
            case "GroupProximity" -> "Group members placed close together in coach " + assignment.coachNumber();
            case "Fairness" -> "Demographic fairness preference honored";
            default -> "Satisfies operational and allocation criteria";
        };
    }

    private String humanReadableTradeOff(String strategyKey, PassengerAllocationAssignment assignment) {
        return switch (strategyKey) {
            case "BerthPreference" -> "Requested berth type was unavailable; assigned best alternative";
            case "InventoryImpact" -> "Chosen seat balances passenger satisfaction with future inventory contiguity";
            case "OperationalConstraint" -> "Sub-optimal placement near coach boundary";
            default -> "Minor trade-off applied for global group optimization";
        };
    }

    private double computeCohesionScore(List<PassengerAllocationAssignment> assignments) {
        if (assignments == null || assignments.size() <= 1) return 100.0;
        long inSameCoach = 0;
        String firstCoach = assignments.get(0).coachNumber();
        for (PassengerAllocationAssignment a : assignments) {
            if (firstCoach != null && firstCoach.equalsIgnoreCase(a.coachNumber())) {
                inSameCoach++;
            }
        }
        return ((double) inSameCoach / assignments.size()) * 100.0;
    }
}
