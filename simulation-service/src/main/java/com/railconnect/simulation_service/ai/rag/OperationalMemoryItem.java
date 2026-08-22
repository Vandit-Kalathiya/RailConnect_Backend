package com.railconnect.simulation_service.ai.rag;

import java.util.List;
import java.util.UUID;

public record OperationalMemoryItem(
        UUID id,
        String sourceType, // INCIDENT | POLICY | STATION_NOTE | AI_DECISION
        String title,
        String content,
        String category,
        List<String> relevanceTags
) {}
