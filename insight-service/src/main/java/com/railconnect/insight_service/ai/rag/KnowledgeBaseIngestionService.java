package com.railconnect.insight_service.ai.rag;

import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.ai.rag.registry.KnowledgeRegistryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.reader.TextReader;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Seeds the Qdrant {@link VectorStore} with RailConnect's railway knowledge base
 * (refund/cancellation policy, station facilities, operations glossary).
 * <p>
 * Implements idempotent one-time ingestion: checks Redis key
 * {@code railconnect:insight:rag:knowledge_ingested} on startup and skips re-ingestion
 * unless explicitly forced or triggered via the {@link #ingestKnowledgeBase(boolean)} API.
 */
@Service
public class KnowledgeBaseIngestionService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseIngestionService.class);
    private static final String KNOWLEDGE_LOCATION_PATTERN = "classpath:knowledge/*.md";
    private static final String REDIS_INGESTION_FLAG =
            "railconnect:insight:rag:knowledge_ingested:" + KnowledgeVersions.CURRENT;
    private static final int EXPECTED_VECTOR_DIM = 1536;

    private static final AtomicBoolean IN_MEMORY_INGESTED = new AtomicBoolean(false);

    private final ObjectProvider<VectorStore> vectorStoreProvider;
    private final ObjectProvider<EmbeddingModel> embeddingModelProvider;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final AiProperties aiProperties;
    private final KnowledgeRegistryService registryService;

    public KnowledgeBaseIngestionService(ObjectProvider<VectorStore> vectorStoreProvider,
                                         ObjectProvider<EmbeddingModel> embeddingModelProvider,
                                         ObjectProvider<StringRedisTemplate> redisTemplateProvider,
                                         AiProperties aiProperties,
                                         KnowledgeRegistryService registryService) {
        this.vectorStoreProvider = vectorStoreProvider;
        this.embeddingModelProvider = embeddingModelProvider;
        this.redisTemplateProvider = redisTemplateProvider;
        this.aiProperties = aiProperties;
        this.registryService = registryService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!aiProperties.getFeatures().isRagEnabled()) {
            log.info("RAG feature is disabled in configuration. Skipping knowledge base ingestion.");
            return;
        }

        boolean forceReingest = aiProperties.getFeatures().isRagReingestOnStartup();
        ingestKnowledgeBase(forceReingest);
    }

    /**
     * Ingests railway policy documents into the Qdrant vector store.
     *
     * @param force if true, bypasses the one-time ingestion check and re-seeds Qdrant
     * @return number of documents successfully ingested
     */
    public synchronized int ingestKnowledgeBase(boolean force) {
        if (!aiProperties.getFeatures().isRagEnabled()) {
            log.info("RAG feature is disabled in configuration. Skipping knowledge base ingestion.");
            return 0;
        }

        if (!force && isAlreadyIngested()) {
            log.info("RAG railway knowledge base has already been ingested into Qdrant vector store. Skipping re-ingestion.");
            return 0;
        }

        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            log.info("RAG enabled but no VectorStore bean is available (Qdrant not reachable/configured) - skipping knowledge base ingestion.");
            return 0;
        }

        EmbeddingModel embeddingModel = embeddingModelProvider.getIfAvailable();
        if (embeddingModel == null) {
            log.info("RAG enabled but no EmbeddingModel bean is available - skipping knowledge base ingestion.");
            return 0;
        }

        try {
            int targetDimension = embeddingModel.dimensions() > 0 ? embeddingModel.dimensions() : EXPECTED_VECTOR_DIM;
            float[] probe = embeddingModel.embed("railconnect health probe");
            if (probe == null || probe.length != targetDimension) {
                log.warn("RAG knowledge base ingestion skipped: configured EmbeddingModel returned vector with dimension {} (expected: {}).",
                        probe != null ? probe.length : 0, targetDimension);
                return 0;
            }
        } catch (Exception probeEx) {
            log.info("RAG knowledge base ingestion skipped: EmbeddingModel is not reachable/active ({}) - service operates without vector store pre-seeding.", probeEx.getMessage());
            return 0;
        }

        int totalIngested = 0;
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(KNOWLEDGE_LOCATION_PATTERN);
            for (Resource resource : resources) {
                List<Document> rawDocuments = new TextReader(resource).get();
                if (rawDocuments.isEmpty()) {
                    continue;
                }

                // Hash the whole document so a change is detected without re-embedding unchanged
                // content. This is what the old single boolean could not express: it recorded only
                // that something had been ingested once, so an edited policy was never picked up.
                String content = rawDocuments.stream()
                        .map(d -> d.getText() != null ? d.getText() : "")
                        .collect(java.util.stream.Collectors.joining("\n"));
                String documentId = resource.getFilename() != null
                        ? resource.getFilename().replaceAll("\\.md$", "")
                        : "unknown";

                KnowledgeRegistryService.IngestionDecision decision = registryService.register(
                        documentId,
                        "operations",
                        KnowledgeVersions.CURRENT,
                        content,
                        "en",
                        resource.getFilename(),
                        null,
                        null,
                        null);

                if (!decision.contentChanged()) {
                    log.debug("Knowledge document '{}' hash unchanged (indexVersion={}); ensuring vectors are present in Qdrant",
                            documentId, decision.indexVersion());
                }

                List<Document> validDocuments = new ArrayList<>();
                for (Document doc : rawDocuments) {
                    String text = doc.getText() != null ? doc.getText().trim() : "";
                    if (text.isEmpty()) {
                        continue;
                    }
                    for (String chunk : splitIntoPolicyChunks(text)) {
                        Map<String, Object> metadata = new HashMap<>(doc.getMetadata());
                        metadata.put("source", resource.getFilename());
                        metadata.put("category", "RAILWAY_POLICY");
                        // Version and window travel with the chunk so a retrieval filter can exclude a
                        // superseded policy without a join back to the registry.
                        metadata.put("documentId", documentId);
                        metadata.put("documentVersion", KnowledgeVersions.CURRENT);
                        metadata.put("indexVersion", decision.indexVersion());
                        metadata.put("language", "en");
                        // The chunk id is stable per document+index version, and mapped to a deterministic
                        // UUID because Qdrant requires point IDs to be valid UUID strings (or unsigned ints).
                        String chunkId = KnowledgeRegistryService.chunkId(
                                documentId, decision.indexVersion(), validDocuments.size());
                        metadata.put("chunkId", chunkId);

                        Document cleanDoc = Document.builder()
                                .id(qdrantPointId(chunkId))
                                .text(chunk)
                                .metadata(metadata)
                                .build();
                        validDocuments.add(cleanDoc);
                    }
                }

                if (!validDocuments.isEmpty()) {
                    try {
                        vectorStore.add(validDocuments);
                        registryService.recordChunks(documentId, decision.indexVersion(), validDocuments.size());
                        totalIngested += validDocuments.size();
                        log.info("Ingested {} chunk(s) for knowledge document '{}' at index version {}",
                                validDocuments.size(), documentId, decision.indexVersion());
                    } catch (Exception vsEx) {
                        log.warn("VectorStore insertion failed for {}: {}", resource.getFilename(), vsEx.getMessage());
                    }
                }
            }

            if (totalIngested > 0) {
                markAsIngested();
                log.info("Successfully ingested {} railway knowledge documents into the Qdrant vector store.", totalIngested);
            }
        } catch (Exception ex) {
            log.warn("Failed to ingest railway knowledge base into the vector store: {}", ex.getMessage());
        }

        return totalIngested;
    }

    /**
     * Converts a human-readable chunk identifier into a deterministic UUID string required by Qdrant.
     */
    static String qdrantPointId(String chunkId) {
        return UUID.nameUUIDFromBytes(chunkId.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /**
     * @return true when the knowledge base has been successfully ingested into Qdrant in this
     *         process or recorded in Redis.
     */
    public boolean isVectorStorePopulated() {
        return isAlreadyIngested();
    }

    /**
     * Splits a markdown document into per-rule/per-paragraph chunks prefixed with the section
     * heading so each policy rule has a focused embedding vector in Qdrant.
     */
    static List<String> splitIntoPolicyChunks(String markdown) {
        List<String> chunks = new ArrayList<>();
        String currentHeading = "";
        for (String line : markdown.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.startsWith("#")) {
                currentHeading = trimmed;
                continue;
            }
            String chunk = currentHeading.isEmpty() ? trimmed : currentHeading + "\n" + trimmed;
            chunks.add(chunk);
        }
        if (chunks.isEmpty() && !markdown.isBlank()) {
            chunks.add(markdown.trim());
        }
        return chunks;
    }

    private boolean isAlreadyIngested() {
        if (IN_MEMORY_INGESTED.get()) {
            return true;
        }
        try {
            StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
            if (redis != null && Boolean.TRUE.equals(redis.hasKey(REDIS_INGESTION_FLAG))) {
                IN_MEMORY_INGESTED.set(true);
                return true;
            }
        } catch (Exception e) {
            log.debug("Could not check Redis for RAG ingestion flag: {}", e.getMessage());
        }
        return false;
    }

    private void markAsIngested() {
        IN_MEMORY_INGESTED.set(true);
        try {
            StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
            if (redis != null) {
                redis.opsForValue().set(REDIS_INGESTION_FLAG, "true");
            }
        } catch (Exception e) {
            log.debug("Could not write RAG ingestion flag to Redis: {}", e.getMessage());
        }
    }
}
