package com.railconnect.train_catalog_service.allocation.availability;

import java.util.BitSet;

public record SeatSegmentOccupancy(
    String seatId,
    String trainOperationId,
    String coachNumber,
    int seatNumber,
    String travelClass,
    String berthType,
    String position,
    boolean isAccessible,
    boolean isNearLavatory,
    String deck,
    BitSet occupiedSegments,
    long version
) {
    public boolean isFreeFor(int fromSegmentIndex, int toSegmentIndexExclusive) {
        BitSet requested = new BitSet();
        requested.set(fromSegmentIndex, toSegmentIndexExclusive);
        BitSet intersection = (BitSet) occupiedSegments.clone();
        intersection.and(requested);
        return intersection.isEmpty();
    }

    public SeatSegmentOccupancy reserve(int fromSegmentIndex, int toSegmentIndexExclusive) {
        BitSet updated = (BitSet) occupiedSegments.clone();
        updated.set(fromSegmentIndex, toSegmentIndexExclusive);
        return new SeatSegmentOccupancy(
            seatId, trainOperationId, coachNumber, seatNumber, travelClass,
            berthType, position, isAccessible, isNearLavatory, deck, updated, version + 1
        );
    }

    public SeatSegmentOccupancy release(int fromSegmentIndex, int toSegmentIndexExclusive) {
        BitSet updated = (BitSet) occupiedSegments.clone();
        updated.clear(fromSegmentIndex, toSegmentIndexExclusive);
        return new SeatSegmentOccupancy(
            seatId, trainOperationId, coachNumber, seatNumber, travelClass,
            berthType, position, isAccessible, isNearLavatory, deck, updated, version + 1
        );
    }

    public byte[] toByteArray() {
        return occupiedSegments.toByteArray();
    }

    public static BitSet fromByteArray(byte[] bytes) {
        return bytes == null || bytes.length == 0 ? new BitSet() : BitSet.valueOf(bytes);
    }
}
