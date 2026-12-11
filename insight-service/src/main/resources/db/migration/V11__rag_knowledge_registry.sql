-- Governed RAG knowledge registry (T21 / Notion Feature 07).
--
-- Replaces a single Redis "knowledge_ingested" boolean. That flag could answer only one question -
-- "has anything ever been ingested?" - which meant a changed document was never re-ingested, a
-- withdrawn document stayed retrievable forever, and there was no way to tell which version of a
-- policy the model had actually cited.

CREATE TABLE IF NOT EXISTS knowledge_document (
    document_id     VARCHAR(120) PRIMARY KEY,
    -- Who owns the content, so a stale policy has a responsible team rather than an anonymous row.
    owner_team      VARCHAR(80)  NOT NULL,
    version         VARCHAR(40)  NOT NULL,
    -- SHA-256 of the content. The basis for re-ingesting only what actually changed.
    content_hash    VARCHAR(64)  NOT NULL,
    language        VARCHAR(10)  NOT NULL DEFAULT 'en',
    -- Validity window. A document past effective_to must not be retrieved as current policy.
    effective_from  TIMESTAMP,
    effective_to    TIMESTAMP,
    -- When this content must be reviewed again. A policy nobody has checked in a year is a risk.
    review_due_at   TIMESTAMP,
    -- ACTIVE / SUPERSEDED / WITHDRAWN. WITHDRAWN is excluded from retrieval entirely.
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    -- Monotonic index version, so a re-ingest can be rolled back to the previous one.
    index_version   BIGINT       NOT NULL DEFAULT 1,
    source_path     VARCHAR(300),
    ingested_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_knowledge_status CHECK (status IN ('ACTIVE', 'SUPERSEDED', 'WITHDRAWN'))
);

CREATE INDEX IF NOT EXISTS idx_knowledge_status ON knowledge_document (status, effective_to);
CREATE INDEX IF NOT EXISTS idx_knowledge_review_due ON knowledge_document (review_due_at);

-- One row per ingested chunk, so a superseded chunk can be found and deleted by id rather than by
-- re-deriving what the previous ingestion produced.
CREATE TABLE IF NOT EXISTS knowledge_chunk (
    id              VARCHAR(200) PRIMARY KEY,
    document_id     VARCHAR(120) NOT NULL REFERENCES knowledge_document(document_id) ON DELETE CASCADE,
    chunk_index     INT          NOT NULL,
    -- Denormalised onto the chunk so a retrieval filter can be applied without a join.
    document_version VARCHAR(40) NOT NULL,
    effective_from  TIMESTAMP,
    effective_to    TIMESTAMP,
    language        VARCHAR(10)  NOT NULL DEFAULT 'en',
    index_version   BIGINT       NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_knowledge_chunk_doc ON knowledge_chunk (document_id, index_version);
