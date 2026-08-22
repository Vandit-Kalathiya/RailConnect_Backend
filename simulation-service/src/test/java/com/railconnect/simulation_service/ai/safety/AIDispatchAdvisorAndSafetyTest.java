package com.railconnect.simulation_service.ai.safety;

import com.railconnect.simulation_service.ai.copilot.AIDispatchAdvisor;
import com.railconnect.simulation_service.ai.copilot.AIDispatchRecommendation;
import com.railconnect.simulation_service.ai.rag.DispatchRAGService;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.dispatch.DispatchActionType;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import com.railconnect.simulation_service.scheduling.conflict.ConflictType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class AIDispatchAdvisorAndSafetyTest {

    private DispatchRAGService ragService;
    private AIDispatchAdvisor advisor;
    private DeterministicSafetyValidator safetyValidator;

    private TrainCatalogDto vandeBharat;
    private TrainCatalogDto passenger;
    private Conflict conflict;

    @BeforeEach
    void setUp() {
        ragService = Mockito.mock(DispatchRAGService.class);
        advisor = new AIDispatchAdvisor(ragService);
        safetyValidator = new DeterministicSafetyValidator();

        UUID vbId = UUID.randomUUID();
        UUID passId = UUID.randomUUID();

        vandeBharat = TrainCatalogDto.builder().id(vbId.toString()).trainNumber("20901").trainType("VANDE_BHARAT").build();
        passenger = TrainCatalogDto.builder().id(passId.toString()).trainNumber("59049").trainType("PASSENGER").build();

        conflict = Conflict.of(
                ConflictType.TRACK_OVERLAP,
                "Track section contention at junction",
                UUID.randomUUID(),
                Instant.now(),
                Instant.now().plusSeconds(600),
                vandeBharat,
                passenger
        );
    }

    @Test
    @DisplayName("AI Advisor recommends holding lower priority passenger train and passes safety validator")
    void advisorRecommendsSafely() {
        when(ragService.retrievePrecedents(any(), anyInt())).thenReturn(List.of());

        AIDispatchRecommendation rec = advisor.recommend(UUID.randomUUID(), conflict);

        assertNotNull(rec);
        assertEquals(DispatchActionType.HOLD, rec.recommendedAction());
        assertTrue(rec.confidenceScore() >= 0.80);

        ValidationResult safety = safetyValidator.validate(rec, conflict);
        assertTrue(safety.isValid());
    }

    @Test
    @DisplayName("Deterministic Safety Validator strictly blocks AI priority inversion hallucinations")
    void blockPriorityInversion() {
        AIDispatchRecommendation invertedRec = new AIDispatchRecommendation(
                UUID.randomUUID(),
                DispatchActionType.HOLD,
                UUID.fromString(vandeBharat.getId()),
                "20901",
                "Hallucinated rationale: Hold Vande Bharat to let local passenger proceed",
                0.95,
                List.of(),
                List.of(),
                300,
                null
        );

        ValidationResult safety = safetyValidator.validate(invertedRec, conflict);

        assertFalse(safety.isValid(), "Deterministic safety must reject priority inversion");
        assertTrue(safety.report().contains("Priority inversion detected"));
    }
}
