package com.railconnect.simulation_service.dispatch.priority;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JunctionArbiterTest {

    private JunctionArbiter junctionArbiter;

    @BeforeEach
    void setUp() {
        junctionArbiter = new JunctionArbiter();
    }

    @Test
    @DisplayName("First train acquires reservation, second train blocked until release")
    void junctionArbitrationLocking() {
        UUID junctionId = UUID.randomUUID();
        UUID train1 = UUID.randomUUID();
        UUID train2 = UUID.randomUUID();

        // Train 1 tries to reserve -> succeeds
        assertTrue(junctionArbiter.tryReserve(junctionId, train1));
        assertTrue(junctionArbiter.isReserved(junctionId));

        // Train 2 tries to reserve same junction -> blocked
        assertFalse(junctionArbiter.tryReserve(junctionId, train2));

        // Train 1 releases junction
        junctionArbiter.release(junctionId, train1);
        assertFalse(junctionArbiter.isReserved(junctionId));

        // Train 2 can now reserve
        assertTrue(junctionArbiter.tryReserve(junctionId, train2));
    }
}
