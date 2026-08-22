package com.railconnect.simulation_service.ai.rag;

import com.railconnect.simulation_service.infrastructure.persistence.repository.OperationalIncidentRepository;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class DispatchRAGService {

    private final QdrantVectorStoreService vectorStore;
    private final OperationalIncidentRepository incidentRepository;

    public List<HistoricalIncidentPrecedent> retrievePrecedents(Conflict conflict, int limit) {
        if (conflict == null) {
            return List.of();
        }

        String query = String.format("%s %s %s",
                conflict.type() != null ? conflict.type().name() : "",
                conflict.description() != null ? conflict.description() : "",
                conflict.trainA() != null ? conflict.trainA().getTrainType() : "");

        List<HistoricalIncidentPrecedent> precedents = vectorStore.searchSimilar(query, limit, 0.25);
        log.info("RAG search for conflict '{}': found {} precedents", conflict.description(), precedents.size());
        return precedents;
    }

    public List<HistoricalIncidentPrecedent> searchByQuery(String query, int limit) {
        return vectorStore.searchSimilar(query, limit, 0.20);
    }
}
