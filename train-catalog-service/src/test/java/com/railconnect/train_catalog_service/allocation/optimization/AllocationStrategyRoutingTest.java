package com.railconnect.train_catalog_service.allocation.optimization;

import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.BookingContext;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.group.FastPathAllocator;
import com.railconnect.train_catalog_service.allocation.group.LargeGroupBranchAndBoundAllocator;
import com.railconnect.train_catalog_service.allocation.group.MediumLocalSearchAllocator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AllocationStrategyRoutingTest {

    private FastPathAllocator fastPath;
    private MediumLocalSearchAllocator mediumPath;
    private LargeGroupBranchAndBoundAllocator complexPath;
    private AllocationStrategySelector selector;

    @BeforeEach
    void setUp() {
        fastPath = Mockito.mock(FastPathAllocator.class);
        Mockito.when(fastPath.type()).thenReturn(AllocationStrategyType.FAST_1_2);

        mediumPath = Mockito.mock(MediumLocalSearchAllocator.class);
        Mockito.when(mediumPath.type()).thenReturn(AllocationStrategyType.MEDIUM_3_4);

        complexPath = Mockito.mock(LargeGroupBranchAndBoundAllocator.class);
        Mockito.when(complexPath.type()).thenReturn(AllocationStrategyType.COMPLEX_5_6);

        selector = new AllocationStrategySelector(fastPath, mediumPath, complexPath);
    }

    private SeatAllocationRequest createRequest(int count) {
        List<PassengerAllocationRequest> passengers = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            passengers.add(PassengerAllocationRequest.create(
                "P" + i, "Pax " + i, 30, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW
            ));
        }
        return new SeatAllocationRequest(
            "REQ-1", "J1", "T1", "OP1", LocalDate.now().plusDays(2),
            "ADI", "ST", 0, 3, passengers, "SLEEPER", null, "G1",
            GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "U1"), 0L
        );
    }

    @ParameterizedTest(name = "Passenger count {0} routes to {1}")
    @CsvSource({
        "1, FAST_1_2",
        "2, FAST_1_2",
        "3, MEDIUM_3_4",
        "4, MEDIUM_3_4",
        "5, COMPLEX_5_6",
        "6, COMPLEX_5_6"
    })
    @DisplayName("Exhaustive 1-6 strategy routing")
    void routesEveryValidPassengerCount(int count, AllocationStrategyType expectedType) {
        SeatAllocationRequest request = createRequest(count);
        AllocationStrategy chosen = selector.select(request);
        assertEquals(expectedType, chosen.type());
    }

    @Test
    @DisplayName("Passenger counts 1 and 2 never invoke medium or complex strategies")
    void soloAndPairNeverInvokeHeavyStrategies() {
        AllocationStrategy s1 = selector.select(createRequest(1));
        assertEquals(AllocationStrategyType.FAST_1_2, s1.type());

        AllocationStrategy s2 = selector.select(createRequest(2));
        assertEquals(AllocationStrategyType.FAST_1_2, s2.type());

        Mockito.verifyNoInteractions(mediumPath, complexPath);
    }

    @Test
    @DisplayName("Passenger counts 3 and 4 never invoke complex strategies")
    void threeAndFourNeverInvokeComplexStrategy() {
        AllocationStrategy s3 = selector.select(createRequest(3));
        assertEquals(AllocationStrategyType.MEDIUM_3_4, s3.type());

        AllocationStrategy s4 = selector.select(createRequest(4));
        assertEquals(AllocationStrategyType.MEDIUM_3_4, s4.type());

        Mockito.verifyNoInteractions(complexPath);
    }

    @Test
    @DisplayName("Invalid counts outside 1..6 throw IllegalStateException")
    void invalidPassengerCountThrows() {
        assertThrows(IllegalStateException.class, () -> selector.select(createRequest(7)));
        assertThrows(IllegalStateException.class, () -> selector.select(createRequest(0)));
    }
}
