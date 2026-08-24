package com.railconnect.insight_service.ai.rag;

import com.railconnect.insight_service.ai.config.AiProperties;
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
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Seeds the Qdrant {@link VectorStore} with RailConnect's railway knowledge base
 * (refund/cancellation policy, station facilities, operations glossary) on startup, so the
 * AI Concierge can ground policy/informational answers via {@code QuestionAnswerAdvisor}
 * (see {@code AiChatService}) instead of hallucinating them.
 * <p>
 * Each source file is loaded as a single {@link Document} keyed by a stable id derived from
 * its filename, so re-running on startup upserts rather than duplicates the collection.
 */
@Component
public class KnowledgeBaseIngestionService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseIngestionService.class);
    private static final String KNOWLEDGE_LOCATION_PATTERN = "classpath:knowledge/*.md";

    private final ObjectProvider<VectorStore> vectorStoreProvider;
    private final ObjectProvider<EmbeddingModel> embeddingModelProvider;
    private final AiProperties aiProperties;

    public KnowledgeBaseIngestionService(ObjectProvider<VectorStore> vectorStoreProvider,
                                         ObjectProvider<EmbeddingModel> embeddingModelProvider,
                                         AiProperties aiProperties) {
        this.vectorStoreProvider = vectorStoreProvider;
        this.embeddingModelProvider = embeddingModelProvider;
        this.aiProperties = aiProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!aiProperties.getFeatures().isRagEnabled()) {
            return;
        }
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            log.info("RAG enabled but no VectorStore bean is available (Qdrant not reachable/configured) - skipping knowledge base ingestion.");
            return;
        }

        EmbeddingModel embeddingModel = embeddingModelProvider.getIfAvailable();
        if (embeddingModel == null) {
            log.info("RAG enabled but no EmbeddingModel bean is available - skipping knowledge base ingestion.");
            return;
        }

        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(KNOWLEDGE_LOCATION_PATTERN);
            int totalIngested = 0;
            for (Resource resource : resources) {
                List<Document> rawDocuments = new TextReader(resource).get();
                List<Document> validDocuments = new ArrayList<>();

                for (Document doc : rawDocuments) {
                    String text = doc.getText() != null ? doc.getText().trim() : "";
                    if (text.isEmpty()) {
                        continue;
                    }

                    try {
                        float[] embedding = embeddingModel.embed(text);
                        if (embedding.length == 0) {
                            log.warn("Embedding model returned empty vector for {}, skipping document.", resource.getFilename());
                            continue;
                        }

                        Map<String, Object> metadata = new HashMap<>(doc.getMetadata());
                        metadata.put("source", resource.getFilename());
                        metadata.put("category", "RAILWAY_POLICY");
                        String stableId = java.util.UUID.nameUUIDFromBytes(
                                ("knowledge:" + resource.getFilename()).getBytes(java.nio.charset.StandardCharsets.UTF_8)
                        ).toString();

                        Document cleanDoc = Document.builder()
                                .id(stableId)
                                .text(text)
                                .metadata(metadata)
                                .build();
                        validDocuments.add(cleanDoc);
                    } catch (Exception embedEx) {
                        log.warn("Could not compute embedding for {}: {}", resource.getFilename(), embedEx.getMessage());
                    }
                }

                if (!validDocuments.isEmpty()) {
                    vectorStore.add(validDocuments);
                    totalIngested += validDocuments.size();
                }
            }
            log.info("Ingested {} railway knowledge documents into the Qdrant vector store.", totalIngested);
        } catch (Exception ex) {
            log.warn("Failed to ingest railway knowledge base into the vector store: {}", ex.getMessage());
        }
    }
}
