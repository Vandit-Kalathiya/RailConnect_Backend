package com.railconnect.insight_service.ai.rag.registry;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * A registered knowledge document.
 * <p>
 * The {@code contentHash} is what makes re-ingestion incremental: only a document whose bytes
 * actually changed is re-embedded. The {@code effectiveFrom}/{@code effectiveTo} window and
 * {@code status} are what keep a superseded or withdrawn policy from being retrieved as current.
 */
@Entity
@Table(name = "knowledge_document")
@Getter
@Setter
@NoArgsConstructor
public class KnowledgeDocumentEntity {

    @Id
    @Column(name = "document_id", length = 120, nullable = false)
    private String documentId;

    @Column(name = "owner_team", length = 80, nullable = false)
    private String ownerTeam;

    @Column(name = "version", length = 40, nullable = false)
    private String version;

    /** SHA-256 of the content; the basis for re-ingesting only what changed. */
    @Column(name = "content_hash", length = 64, nullable = false)
    private String contentHash;

    @Column(name = "language", length = 10, nullable = false)
    private String language = "en";

    @Column(name = "effective_from")
    private Instant effectiveFrom;

    @Column(name = "effective_to")
    private Instant effectiveTo;

    @Column(name = "review_due_at")
    private Instant reviewDueAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private KnowledgeStatus status = KnowledgeStatus.ACTIVE;

    /** Monotonic index version, so a re-ingest can be rolled back to the previous one. */
    @Column(name = "index_version", nullable = false)
    private long indexVersion = 1;

    @Column(name = "source_path", length = 300)
    private String sourcePath;

    @Column(name = "ingested_at", nullable = false)
    private Instant ingestedAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    /**
     * Whether this document may be retrieved at {@code now}.
     * <p>
     * A document is retrievable only when it is {@code ACTIVE} and inside its validity window. A
     * withdrawn policy, or one whose effective period has ended, must never be presented as current
     * guidance — that is the failure this check exists to prevent.
     */
    public boolean isRetrievableAt(Instant now) {
        if (status != KnowledgeStatus.ACTIVE) {
            return false;
        }
        if (effectiveFrom != null && effectiveFrom.isAfter(now)) {
            return false;
        }
        return effectiveTo == null || !effectiveTo.isBefore(now);
    }

    /** Whether the content is due for review. Surfaced, not enforced: an overdue policy is a risk signal. */
    public boolean isReviewOverdueAt(Instant now) {
        return reviewDueAt != null && reviewDueAt.isBefore(now);
    }
}
