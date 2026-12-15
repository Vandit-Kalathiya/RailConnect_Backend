package com.railconnect.insight_service.ai.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * In-process fallback retriever over {@code classpath:knowledge/*.md}.
 * <p>
 * Used when Qdrant or an {@code EmbeddingModel} is unavailable/unpopulated so policy, Tatkal,
 * baggage, and station-facility questions still receive grounded, sanitized reference chunks
 * instead of falling back to model guesswork.
 */
@Component
public class LocalKnowledgeRetriever {

    private static final Logger log = LoggerFactory.getLogger(LocalKnowledgeRetriever.class);
    private static final String KNOWLEDGE_LOCATION_PATTERN = "classpath:knowledge/*.md";
    private static final Pattern WORD_PATTERN = Pattern.compile("[a-z0-9]{2,}");
    private static final Set<String> STOP_WORDS = Set.of(
            "what", "is", "the", "are", "for", "and", "or", "in", "on", "of", "to", "a", "an",
            "can", "how", "do", "does", "my", "me", "tell", "about", "please", "with", "if",
            "when", "where", "which", "any", "there", "there?", "rules", "rule", "policy", "policies");

    private final List<KnowledgeChunk> chunks;

    public LocalKnowledgeRetriever() {
        this.chunks = loadChunks();
    }

    /**
     * Retrieves up to {@code topK} sanitized chunks relevant to {@code query}, wrapped in
     * {@code <retrieved_reference>} delimiters via {@link RetrievedContentSanitizer}.
     */
    public String retrieveAsUntrustedReference(String query, int topK) {
        if (query == null || query.isBlank() || chunks.isEmpty() || topK <= 0) {
            return "";
        }
        Set<String> queryTerms = tokenize(query);
        if (queryTerms.isEmpty()) {
            return "";
        }

        List<ScoredChunk> scored = new ArrayList<>();
        for (KnowledgeChunk chunk : chunks) {
            int score = scoreChunk(queryTerms, chunk);
            if (score > 0) {
                scored.add(new ScoredChunk(chunk.text(), score));
            }
        }
        scored.sort(Comparator.comparingInt(ScoredChunk::score).reversed());

        List<String> top = scored.stream()
                .limit(topK)
                .map(ScoredChunk::text)
                .toList();
        return RetrievedContentSanitizer.wrapAsUntrustedReference(top);
    }

    private static int scoreChunk(Set<String> queryTerms, KnowledgeChunk chunk) {
        int score = 0;
        for (String term : queryTerms) {
            if (chunk.terms().contains(term)) {
                score += 2;
            } else {
                for (String chunkTerm : chunk.terms()) {
                    if (chunkTerm.startsWith(term) || term.startsWith(chunkTerm)
                            || (term.length() >= 4 && isWithinOneEdit(term, chunkTerm))) {
                        score += 1;
                        break;
                    }
                }
            }
        }
        return score;
    }

    private static boolean isWithinOneEdit(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) {
            return false;
        }
        int i = 0;
        int j = 0;
        int edits = 0;
        while (i < a.length() && j < b.length()) {
            if (a.charAt(i) == b.charAt(j)) {
                i++;
                j++;
            } else {
                if (++edits > 1) {
                    return false;
                }
                if (a.length() > b.length()) {
                    i++;
                } else if (b.length() > a.length()) {
                    j++;
                } else {
                    i++;
                    j++;
                }
            }
        }
        if (i < a.length() || j < b.length()) {
            edits++;
        }
        return edits <= 1;
    }

    private static Set<String> tokenize(String text) {
        Set<String> tokens = new LinkedHashSet<>();
        Matcher matcher = WORD_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String token = matcher.group();
            if (!STOP_WORDS.contains(token)) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    private static List<KnowledgeChunk> loadChunks() {
        List<KnowledgeChunk> loaded = new ArrayList<>();
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(KNOWLEDGE_LOCATION_PATTERN);
            for (Resource resource : resources) {
                String content = resource.getContentAsString(StandardCharsets.UTF_8);
                for (String chunkText : KnowledgeBaseIngestionService.splitIntoPolicyChunks(content)) {
                    loaded.add(new KnowledgeChunk(chunkText, tokenize(chunkText)));
                }
            }
            log.info("Loaded {} local knowledge chunks from {}", loaded.size(), KNOWLEDGE_LOCATION_PATTERN);
        } catch (IOException ex) {
            log.warn("Could not load local knowledge chunks: {}", ex.getMessage());
        }
        return List.copyOf(loaded);
    }

    private record KnowledgeChunk(String text, Set<String> terms) {
    }

    private record ScoredChunk(String text, int score) {
    }
}
