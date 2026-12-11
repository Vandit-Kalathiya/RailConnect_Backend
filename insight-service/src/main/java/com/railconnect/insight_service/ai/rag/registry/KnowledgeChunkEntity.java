package com.railconnect.insight_service.ai.rag.registry;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * One ingested chunk of a knowledge document.
 * <p>
 * Tracked so a superseded chunk can be deleted by id. Without this, replacing a document's content
 * would leave the old chunks in the vector store and the model could cite a policy that no longer
 * exists — the stale-answer failure this registry prevents.
 */
@Entity
@Table(name = "knowledge_chunk")
@Getter
@Setter
@NoArgsConstructor
public class KnowledgeChunkEntity {

    @Id
    @Column(name = "id", length = 200, nullable = false)
    private String id;

    @Column(name = "document_id", length = 120, nullable = false)
    private String documentId;

    @Column(name = "chunk_index", nullable = false)
    private int chunkIndex;

    /** Denormalised so a retrieval filter needs no join back to the document. */
    @Column(name = "document_version", length = 40, nullable = false)
    private String documentVersion;

    @Column(name = "effective_from")
    private Instant effectiveFrom;

    @Column(name = "effective_to")
    private Instant effectiveTo;

    @Column(name = "language", length = 10, nullable = false)
    private String language = "en";

    @Column(name = "index_version", nullable = false)
    private long indexVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
