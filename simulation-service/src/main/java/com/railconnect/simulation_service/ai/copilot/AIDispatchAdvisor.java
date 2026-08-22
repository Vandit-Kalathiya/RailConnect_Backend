package com.railconnect.simulation_service.ai.copilot;

import com.railconnect.simulation_service.ai.rag.DispatchRAGService;
import com.railconnect.simulation_service.ai.rag.HistoricalIncidentPrecedent;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.dispatch.DispatchActionType;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AIDispatchAdvisor {

    private final DispatchRAGService ragService;

    public AIDispatchRecommendation recommend(UUID simulationId, Conflict conflict) {
        if (conflict == null || conflict.trainA() == null) {
            return null;
        }

        List<HistoricalIncidentPrecedent> precedents = ragService.retrievePrecedents(conflict, 3);
        List<String> citations = new ArrayList<>();
        for (HistoricalIncidentPrecedent p : precedents) {
            citations.add(String.format("Incident #%s: %s -> Applied '%s' (Recovered %d min, score %.2f)",
                    p.incidentId().toString().substring(0, 8), p.summary(), p.resolutionApplied(),
                    p.delayRecoveredMinutes(), p.effectivenessScore()));
        }

        TrainCatalogDto trainA = conflict.trainA();
        TrainCatalogDto trainB = conflict.trainB();

        UUID trainAUuid = parseOrGenerateUuid(trainA.getId());

        if (trainB == null) {
            return new AIDispatchRecommendation(
                    UUID.randomUUID(),
                    DispatchActionType.HOLD,
                    trainAUuid,
                    trainA.getTrainNumber(),
                    "Hold train for signal clearance as per standard protocol",
                    0.90,
                    List.of("Short 3-minute dwell extension"),
                    citations,
                    180,
                    null
            );
        }

        TrainCatalogDto higher = trainA;
        TrainCatalogDto lower = trainB;

        List<String> tradeOffs = List.of(
                String.format("Train %s proceeds on-time with 0 penalty", higher.getTrainNumber()),
                String.format("Train %s held in siding/block for ~5 minutes", lower.getTrainNumber())
        );

        String rationale = String.format(
                "Priority preservation: %s %s given uninterrupted passage ahead of %s %s based on operational hierarchy and %d historical precedent(s).",
                higher.getTrainType(), higher.getTrainNumber(), lower.getTrainType(), lower.getTrainNumber(), precedents.size()
        );

        double confidence = precedents.isEmpty() ? 0.82 : Math.min(0.98, 0.85 + (precedents.size() * 0.04));
        UUID lowerUuid = parseOrGenerateUuid(lower.getId());

        return new AIDispatchRecommendation(
                UUID.randomUUID(),
                DispatchActionType.HOLD,
                lowerUuid,
                lower.getTrainNumber(),
                rationale,
                confidence,
                tradeOffs,
                citations,
                300,
                null
        );
    }

    private UUID parseOrGenerateUuid(String id) {
        if (id == null) return UUID.randomUUID();
        try {
            return UUID.fromString(id);
        } catch (Exception e) {
            return UUID.nameUUIDFromBytes(id.getBytes());
        }
    }
}
