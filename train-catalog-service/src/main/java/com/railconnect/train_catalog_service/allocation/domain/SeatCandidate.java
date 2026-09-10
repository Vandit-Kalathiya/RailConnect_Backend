package com.railconnect.train_catalog_service.allocation.domain;

public record SeatCandidate(
    String seatId,
    String coachId,
    String coachNumber,
    int seatNumber,
    String travelClass,
    String berthType,
    String position,
    boolean isAccessible,
    boolean isNearLavatory,
    String deck,
    double preScore
) {
    public SeatCandidate withPreScore(double score) {
        return new SeatCandidate(
            seatId, coachId, coachNumber, seatNumber, travelClass,
            berthType, position, isAccessible, isNearLavatory, deck, score
        );
    }
}
