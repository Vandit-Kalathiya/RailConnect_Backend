package com.railconnect.simulation_service.ai.rag;

import com.railconnect.simulation_service.ai.model.OperationalIncident;
import com.railconnect.simulation_service.simulation.delay.DelayCause;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class QdrantVectorStoreService {

    private static final int VECTOR_DIM = 128;
    private final Map<UUID, VectorEntry> inMemoryStore = new ConcurrentHashMap<>();

    @Autowired(required = false)
    private VectorStore springAiVectorStore;

    public void indexIncident(OperationalIncident incident) {
        if (incident == null || incident.getId() == null) {
            return;
        }

        String text = buildIndexableText(incident);
        float[] embedding = embed(text);

        // 1. Maintain in-memory vector store for instant fallback & fast local testing
        inMemoryStore.put(incident.getId(), new VectorEntry(incident, embedding));

        // 2. Delegate to Spring AI VectorStore (Qdrant) when available
        if (springAiVectorStore != null) {
            try {
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("sourceType", "OPERATIONAL_INCIDENT");
                metadata.put("incidentId", incident.getId().toString());
                if (incident.getSimulationId() != null) metadata.put("simulationId", incident.getSimulationId().toString());
                if (incident.getCause() != null) metadata.put("cause", incident.getCause().name());
                if (incident.getSectionCode() != null) metadata.put("sectionCode", incident.getSectionCode());
                if (incident.getStationCode() != null) metadata.put("stationCode", incident.getStationCode());
                if (incident.getResolutionApplied() != null) metadata.put("resolutionApplied", incident.getResolutionApplied());
                metadata.put("delayRecoveredMinutes", incident.getDelayRecoveredMinutes());
                metadata.put("effectivenessScore", incident.getEffectivenessScore());

                Document doc = new Document(incident.getId().toString(), text, metadata);
                springAiVectorStore.add(List.of(doc));
                log.info("Ingested document into Spring AI Qdrant Vector Store: id={}", incident.getId());
            } catch (Exception e) {
                log.warn("Could not write to Spring AI VectorStore (falling back to in-memory semantic index): {}", e.getMessage());
            }
        }

        log.debug("Indexed operational incident: id={}, summary={}", incident.getId(), incident.getSummary());
    }

    public void indexMemoryItem(OperationalMemoryItem item) {
        if (item == null || item.id() == null) {
            return;
        }

        String text = String.format("%s. %s [%s] %s",
                item.title() != null ? item.title() : "",
                item.content() != null ? item.content() : "",
                item.sourceType() != null ? item.sourceType() : "GENERAL",
                item.relevanceTags() != null ? String.join(" ", item.relevanceTags()) : "");

        float[] embedding = embed(text);

        OperationalIncident incidentRepresentation = OperationalIncident.builder()
                .id(item.id())
                .summary(item.title() + ": " + item.content())
                .cause(DelayCause.TRACK_CONGESTION)
                .resolutionApplied(item.title())
                .delayRecoveredMinutes(10)
                .effectivenessScore(0.98)
                .build();

        inMemoryStore.put(item.id(), new VectorEntry(incidentRepresentation, embedding));

        if (springAiVectorStore != null) {
            try {
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("sourceType", item.sourceType());
                metadata.put("title", item.title());
                metadata.put("category", item.category());
                if (item.relevanceTags() != null) metadata.put("tags", String.join(",", item.relevanceTags()));

                Document doc = new Document(item.id().toString(), text, metadata);
                springAiVectorStore.add(List.of(doc));
                log.info("Ingested memory item into Spring AI Qdrant Vector Store: type={}, id={}", item.sourceType(), item.id());
            } catch (Exception e) {
                log.warn("Could not write memory item to Spring AI VectorStore: {}", e.getMessage());
            }
        }
    }

    public List<HistoricalIncidentPrecedent> searchSimilar(String query, int topK, double minScore) {
        if (query == null || query.trim().isEmpty()) {
            return Collections.emptyList();
        }

        // Try Spring AI VectorStore first if configured
        if (springAiVectorStore != null) {
            try {
                SearchRequest request = SearchRequest.builder()
                        .query(query)
                        .topK(topK)
                        .similarityThreshold(minScore)
                        .build();

                List<Document> docs = springAiVectorStore.similaritySearch(request);
                if (!docs.isEmpty()) {
                    List<HistoricalIncidentPrecedent> precedents = new ArrayList<>(docs.size());
                    for (Document doc : docs) {
                        Map<String, Object> meta = doc.getMetadata();
                        UUID id = UUID.fromString(doc.getId());
                        String summary = doc.getText();
                        DelayCause cause = meta.containsKey("cause") ? DelayCause.valueOf((String) meta.get("cause")) : DelayCause.TRACK_CONGESTION;
                        String res = (String) meta.getOrDefault("resolutionApplied", "Resolved");
                        int recMin = meta.containsKey("delayRecoveredMinutes") ? ((Number) meta.get("delayRecoveredMinutes")).intValue() : 0;
                        double eff = meta.containsKey("effectivenessScore") ? ((Number) meta.get("effectivenessScore")).doubleValue() : 1.0;
                        double score = doc.getScore() != null ? doc.getScore() : 1.0;

                        precedents.add(new HistoricalIncidentPrecedent(id, summary, cause, res, recMin, eff, score));
                    }
                    return precedents;
                }
            } catch (Exception e) {
                log.debug("Spring AI VectorStore search failed, using in-memory semantic fallback: {}", e.getMessage());
            }
        }

        // Fallback to in-memory cosine-similarity search
        if (inMemoryStore.isEmpty()) {
            return Collections.emptyList();
        }

        float[] queryEmbedding = embed(query);
        List<ScoredEntry> scored = new ArrayList<>();

        for (VectorEntry entry : inMemoryStore.values()) {
            double similarity = cosineSimilarity(queryEmbedding, entry.embedding());
            if (similarity >= minScore) {
                scored.add(new ScoredEntry(entry.incident(), similarity));
            }
        }

        scored.sort(Comparator.comparingDouble(ScoredEntry::similarity).reversed());

        int limit = Math.min(topK, scored.size());
        List<HistoricalIncidentPrecedent> results = new ArrayList<>(limit);

        for (int i = 0; i < limit; i++) {
            ScoredEntry s = scored.get(i);
            OperationalIncident inc = s.incident();
            results.add(new HistoricalIncidentPrecedent(
                    inc.getId(),
                    inc.getSummary(),
                    inc.getCause(),
                    inc.getResolutionApplied(),
                    inc.getDelayRecoveredMinutes(),
                    inc.getEffectivenessScore(),
                    s.similarity()
            ));
        }

        return results;
    }

    public int size() {
        return inMemoryStore.size();
    }

    public void clear() {
        inMemoryStore.clear();
    }

    private String buildIndexableText(OperationalIncident incident) {
        return String.format("%s %s %s %s %s",
                incident.getSummary() != null ? incident.getSummary() : "",
                incident.getCause() != null ? incident.getCause().name() : "",
                incident.getSectionCode() != null ? incident.getSectionCode() : "",
                incident.getStationCode() != null ? incident.getStationCode() : "",
                incident.getResolutionApplied() != null ? incident.getResolutionApplied() : "");
    }

    private float[] embed(String text) {
        float[] vec = new float[VECTOR_DIM];
        if (text == null || text.isEmpty()) {
            return vec;
        }

        String[] tokens = text.toLowerCase().split("\\W+");
        for (String token : tokens) {
            if (token.isEmpty()) continue;
            int hash = Math.abs(token.hashCode());
            int idx = hash % VECTOR_DIM;
            vec[idx] += 1.0f;

            // Character bigrams for fuzzy similarity
            for (int i = 0; i < token.length() - 1; i++) {
                int biHash = Math.abs((token.charAt(i) * 31 + token.charAt(i + 1)));
                vec[biHash % VECTOR_DIM] += 0.5f;
            }
        }

        // L2 Normalize
        double norm = 0.0;
        for (float v : vec) {
            norm += v * v;
        }
        if (norm > 0) {
            float invNorm = (float) (1.0 / Math.sqrt(norm));
            for (int i = 0; i < VECTOR_DIM; i++) {
                vec[i] *= invNorm;
            }
        }

        return vec;
    }

    private double cosineSimilarity(float[] a, float[] b) {
        double dot = 0.0;
        for (int i = 0; i < VECTOR_DIM; i++) {
            dot += a[i] * b[i];
        }
        return Math.max(0.0, Math.min(1.0, dot));
    }

    private record VectorEntry(OperationalIncident incident, float[] embedding) {}
    private record ScoredEntry(OperationalIncident incident, double similarity) {}
}
