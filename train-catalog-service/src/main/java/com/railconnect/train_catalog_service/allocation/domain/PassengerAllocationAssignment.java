package com.railconnect.train_catalog_service.allocation.domain;

import java.util.Map;

public record PassengerAllocationAssignment(
    String assignmentId,
    String passengerId,
    String seatId,
    String coachNumber,
    int seatNumber,
    String berthType,
    String position,
    int fromSegmentIndex,
    int toSegmentIndexExclusive,
    String status, // "CONFIRMED", "RAC", "WAITLIST"
    int queuePosition,
    double score,
    Map<String, Double> scoreBreakdown
) {
    public static PassengerAllocationAssignment confirmed(
        String assignmentId,
        String passengerId,
        SeatCandidate candidate,
        int fromSegment,
        int toSegment,
        double score,
        Map<String, Double> scoreBreakdown
    ) {
        return new PassengerAllocationAssignment(
            assignmentId,
            passengerId,
            candidate.seatId(),
            candidate.coachNumber(),
            candidate.seatNumber(),
            candidate.berthType(),
            candidate.position(),
            fromSegment,
            toSegment,
            "CONFIRMED",
            0,
            score,
            scoreBreakdown
        );
    }

    public static PassengerAllocationAssignment rac(
        String assignmentId,
        String passengerId,
        int queuePosition,
        int fromSegment,
        int toSegment
    ) {
        return new PassengerAllocationAssignment(
            assignmentId,
            passengerId,
            null,
            null,
            0,
            "RAC",
            "RAC",
            fromSegment,
            toSegment,
            "RAC",
            queuePosition,
            0.0,
            Map.of("RAC_OVERFLOW", 0.0)
        );
    }

    public static PassengerAllocationAssignment waitlist(
        String assignmentId,
        String passengerId,
        int queuePosition,
        int fromSegment,
        int toSegment
    ) {
        return new PassengerAllocationAssignment(
            assignmentId,
            passengerId,
            null,
            null,
            0,
            "WAITLIST",
            "WAITLIST",
            fromSegment,
            toSegment,
            "WAITLIST",
            queuePosition,
            0.0,
            Map.of("WAITLIST_OVERFLOW", 0.0)
        );
    }
}
