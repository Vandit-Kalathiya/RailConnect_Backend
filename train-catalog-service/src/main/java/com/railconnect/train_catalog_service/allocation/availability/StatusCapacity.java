package com.railconnect.train_catalog_service.allocation.availability;

public record StatusCapacity(
    int confirmedAvailable,
    int totalConfirmed,
    int racAvailable,
    int totalRac,
    int waitlistAvailable,
    int totalWaitlist,
    int currentRacPosition,
    int currentWaitlistPosition
) {
    public boolean hasRac() {
        return racAvailable > 0;
    }

    public boolean hasWaitlist() {
        return waitlistAvailable > 0;
    }

    public int nextRacPosition() {
        return currentRacPosition + 1;
    }

    public int nextWaitlistPosition() {
        return currentWaitlistPosition + 1;
    }

    public static StatusCapacity standard(int confirmed, int rac, int waitlist) {
        return new StatusCapacity(confirmed, confirmed, rac, rac, waitlist, waitlist, 0, 0);
    }
}
