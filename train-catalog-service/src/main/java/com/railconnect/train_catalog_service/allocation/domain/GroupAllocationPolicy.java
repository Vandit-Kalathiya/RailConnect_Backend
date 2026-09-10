package com.railconnect.train_catalog_service.allocation.domain;

public record GroupAllocationPolicy(
    boolean keepTogether,
    int maxSeparation,
    boolean hardConstraint
) {
    public static GroupAllocationPolicy defaultPolicy() {
        return new GroupAllocationPolicy(true, 8, false);
    }
}
