package com.railconnect.insight_service.ai.rag.registry;

/**
 * Lifecycle of a knowledge document.
 * <p>
 * {@code WITHDRAWN} is a first-class state rather than a delete: a policy that has been retracted
 * must stop being retrievable immediately, but the record of what was published and when must
 * survive for audit.
 */
public enum KnowledgeStatus {
    /** Current and retrievable. */
    ACTIVE,
    /** Replaced by a newer version; kept for history, excluded from retrieval. */
    SUPERSEDED,
    /** Retracted. Excluded from retrieval entirely. */
    WITHDRAWN
}
