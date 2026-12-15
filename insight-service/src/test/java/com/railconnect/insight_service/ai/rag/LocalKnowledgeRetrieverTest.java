package com.railconnect.insight_service.ai.rag;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalKnowledgeRetrieverTest {

    private final LocalKnowledgeRetriever retriever = new LocalKnowledgeRetriever();

    @Test
    void retrievesRefundPolicyChunksWrappedAsUntrustedReference() {
        String ref = retriever.retrieveAsUntrustedReference("What is the cancellation and refund policy?", 4);

        assertTrue(ref.startsWith("<retrieved_reference>"));
        assertTrue(ref.endsWith("</retrieved_reference>"));
        assertTrue(ref.contains("48 hours"), "expected refund tiers in: " + ref);
    }

    @Test
    void retrievesTatkalPolicyChunks() {
        String ref = retriever.retrieveAsUntrustedReference("Tatkal AC quota rules", 4);

        assertTrue(ref.contains("10:00 AM IST"), "expected Tatkal AC timing in: " + ref);
        assertTrue(ref.contains("non-refundable"), "expected Tatkal refund rule in: " + ref);
    }

    @Test
    void retrievesPlatformGuideChunks() {
        String ref = retriever.retrieveAsUntrustedReference("What payment methods and MFA security does RailConnect support?", 4);

        assertTrue(ref.contains("UPI"), "expected payment methods in: " + ref);
    }

    @Test
    void retrievesBaggageAllowanceChunks() {
        String ref = retriever.retrieveAsUntrustedReference("How much luggage is allowed in 3A?", 4);

        assertTrue(ref.contains("40 kg"), "expected 3A baggage allowance in: " + ref);
    }

    @Test
    void unrelatedQueryReturnsEmptyReference() {
        String ref = retriever.retrieveAsUntrustedReference("quantum entanglement", 4);
        assertTrue(ref.isEmpty());
    }

    @Test
    void blankQueryReturnsEmptyReference() {
        assertFalse(retriever.retrieveAsUntrustedReference("   ", 4).contains("<retrieved_reference>"));
    }

    @Test
    void retrievesRefundPolicyChunksWithTypo() {
        String ref = retriever.retrieveAsUntrustedReference("can you say about refund polcy.?", 4);

        assertTrue(ref.contains("48 hours"), "expected refund tiers even with typo in: " + ref);
    }

    @Test
    void qdrantPointIdIsValidDeterministicUuid() {
        String id1 = KnowledgeBaseIngestionService.qdrantPointId("tatkal-and-booking-rules#v2#0");
        String id2 = KnowledgeBaseIngestionService.qdrantPointId("tatkal-and-booking-rules#v2#0");
        java.util.UUID parsed = java.util.UUID.fromString(id1);
        org.junit.jupiter.api.Assertions.assertEquals(id1, id2);
        org.junit.jupiter.api.Assertions.assertEquals(parsed.toString(), id1);
    }
}
