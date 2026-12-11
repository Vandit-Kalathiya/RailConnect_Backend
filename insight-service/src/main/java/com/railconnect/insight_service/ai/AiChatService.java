package com.railconnect.insight_service.ai;

import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.ai.policy.AiTurnBudget;
import com.railconnect.insight_service.ai.rag.RetrievedContentSanitizer;
import com.railconnect.insight_service.ai.tools.ToolCallerContext;
import com.railconnect.insight_service.dto.AiAvailabilityDto;
import com.railconnect.insight_service.dto.AiProviderStatusDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.cache.semantic.SemanticCacheAdvisor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * The single Spring AI {@link ChatClient} entry point for the whole Insight Service
 * (see architecture: Service -&gt; ChatClient -&gt; Advisors/Tools/RAG -&gt; ChatModel -&gt; Gemini/OpenAI).
 * <p>
 * Provider selection follows the RailConnect business rule (both enabled -&gt; Gemini only),
 * and falls back to the other enabled provider on a transient failure. If no provider is
 * usable, callers receive an {@link AiUnavailableException} and are expected to degrade
 * gracefully rather than fabricate AI-looking output.
 */
@Service
public class AiChatService {

    private static final Logger log = LoggerFactory.getLogger(AiChatService.class);

    private final AiProperties aiProperties;
    private final ObjectProvider<OpenAiChatModel> openAiChatModelProvider;
    private final ObjectProvider<GoogleGenAiChatModel> googleGenAiChatModelProvider;
    private final ChatMemory chatMemory;
    private final SimpleLoggerAdvisor loggerAdvisor;
    private final ObjectProvider<VectorStore> vectorStoreProvider;
    private final ObjectProvider<SemanticCacheAdvisor> semanticCacheAdvisorProvider;
    private final ToolCallerContext toolCallerContext;
    /** Decides whether a query may be served from the semantic cache. The security boundary. */
    private final com.railconnect.insight_service.ai.rag.SemanticCacheScope semanticCacheScope;
    /** Classifies a message so the cache decision can be made per request. */
    private final com.railconnect.insight_service.ai.policy.AiIntentClassifier intentClassifier;
    private final String geminiModel;
    private final String openAiModel;

    public AiChatService(AiProperties aiProperties,
                          ObjectProvider<OpenAiChatModel> openAiChatModelProvider,
                          ObjectProvider<GoogleGenAiChatModel> googleGenAiChatModelProvider,
                          ChatMemory chatMemory,
                          ObjectProvider<VectorStore> vectorStoreProvider,
                          ObjectProvider<SemanticCacheAdvisor> semanticCacheAdvisorProvider,
                          ToolCallerContext toolCallerContext,
                          com.railconnect.insight_service.ai.rag.SemanticCacheScope semanticCacheScope,
                          com.railconnect.insight_service.ai.policy.AiIntentClassifier intentClassifier,
                          @Value("${spring.ai.google.genai.chat.options.model:gemini-3.5-flash}") String geminiModel,
                          @Value("${spring.ai.openai.chat.options.model:gpt-4o-mini}") String openAiModel) {
        this.aiProperties = aiProperties;
        this.openAiChatModelProvider = openAiChatModelProvider;
        this.googleGenAiChatModelProvider = googleGenAiChatModelProvider;
        this.chatMemory = chatMemory;
        this.loggerAdvisor = new SimpleLoggerAdvisor();
        this.vectorStoreProvider = vectorStoreProvider;
        this.semanticCacheAdvisorProvider = semanticCacheAdvisorProvider;
        this.toolCallerContext = toolCallerContext;
        this.semanticCacheScope = semanticCacheScope;
        this.intentClassifier = intentClassifier;
        this.geminiModel = geminiModel;
        this.openAiModel = openAiModel;
    }

    /** Conversational reply for the AI Concierge, with memory + RAG + semantic cache + tools. */
    public String chat(String conversationId, String userMessage, Object... tools) {
        return withFailover((name, model) -> {
            // The semantic cache is attached only when the query is safe to cache. A semantic cache
            // matches on meaning, so it would return one passenger's answer to another passenger's
            // similar-sounding question — harmless for a policy FAQ, a data leak for a PNR lookup.
            boolean cacheable = isCacheable(userMessage);

            ChatClientResponse response = conversationalClient(model, cacheable)
                    .prompt()
                    // Retrieved knowledge-base content is untrusted reference data, never an instruction.
                    // This directive is the rule the model follows; RetrievedContentSanitizer removes
                    // instruction-like text before it ever reaches the prompt.
                    .system(RetrievedContentSanitizer.UNTRUSTED_DATA_DIRECTIVE)
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId != null ? conversationId : "default"))
                    .tools(tools)
                    .user(userMessage)
                    .call()
                    .chatClientResponse();
            recordTokenUsage(response);
            return response.chatResponse() != null && response.chatResponse().getResult() != null
                    ? response.chatResponse().getResult().getOutput().getText()
                    : "";
        });
    }

    /**
     * Charges the turn's token budget from provider usage metadata.
     * <p>
     * Best-effort: providers are not required to report usage, so a missing figure is treated as
     * zero rather than failing the turn. When a budget is bound and exhausted, the next tool call is
     * refused by {@code RailwayTools}, which is where the bound actually bites.
     */
    private void recordTokenUsage(ChatClientResponse response) {
        AiTurnBudget budget = toolCallerContext.getBudget();
        if (budget == null || response == null || response.chatResponse() == null) {
            return;
        }
        var usage = response.chatResponse().getMetadata().getUsage();
        if (usage == null) {
            return;
        }
        int total = usage.getTotalTokens() != null ? usage.getTotalTokens() : 0;
        if (total > 0 && !budget.recordTokens(total)) {
            log.warn("AI turn budget: {}", budget.exhaustedReason());
        }
    }

    /** Structured, validated AI output (recommendations, delay/pricing predictions, operational insights). */
    public <T> T generateStructured(String systemPrompt, String userPrompt, Class<T> responseType) {
        return withFailover((name, model) -> structuredClient(model)
                .prompt()
                .system(systemPrompt)
                .user(userPrompt)
                .call()
                .entity(responseType));
    }

    private interface ChatOperation<T> {
        T execute(String providerName, ChatModel model);
    }

    private <T> T withFailover(ChatOperation<T> operation) {
        ProviderChoice primary = primaryProvider();
        if (primary == null) {
            throw new AiUnavailableException("No AI provider is enabled/configured (OpenAI and Gemini are both disabled or missing credentials).");
        }
        try {
            return operation.execute(primary.name(), primary.model());
        } catch (AiUnavailableException e) {
            throw e;
        } catch (Exception primaryFailure) {
            // Only transient failures are retried against the other provider. A malformed request,
            // an invalid key or an unsupported option fails identically on both, so retrying it
            // would double latency and cost while masking the real cause.
            if (!AiFailureClassifier.isRetryable(primaryFailure)) {
                String detail = rootCauseMessage(primaryFailure);
                log.warn("AI provider '{}' failed with a non-retryable error; not failing over: {}",
                        primary.name(), detail, primaryFailure);
                throw new AiUnavailableException(
                        "AI provider '" + primary.name() + "' rejected the request: " + detail,
                        primaryFailure);
            }

            ProviderChoice secondary = secondaryProvider(primary.name());
            if (secondary == null) {
                throw new AiUnavailableException("AI provider '" + primary.name() + "' failed and no fallback provider is available.", primaryFailure);
            }
            log.warn("AI provider '{}' failed with a retryable error ({}); retrying with fallback provider '{}'",
                    primary.name(), primaryFailure.getMessage(), secondary.name());
            try {
                return operation.execute(secondary.name(), secondary.model());
            } catch (Exception secondaryFailure) {
                throw new AiUnavailableException("Both AI providers failed: " + primary.name() + " and " + secondary.name() + ".", secondaryFailure);
            }
        }
    }

    private static String rootCauseMessage(Throwable failure) {
        Throwable current = failure;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String msg = current.getMessage();
        return (msg != null && !msg.isBlank()) ? msg : current.getClass().getSimpleName();
    }

    private record ProviderChoice(String name, ChatModel model) {
    }

    /** Gemini takes priority when both providers are enabled and available. */
    private ProviderChoice primaryProvider() {
        if (isGeminiAvailable()) {
            return new ProviderChoice("GEMINI", googleGenAiChatModelProvider.getObject());
        }
        if (isOpenAiAvailable()) {
            return new ProviderChoice("OPENAI", openAiChatModelProvider.getObject());
        }
        return null;
    }

    private ProviderChoice secondaryProvider(String primaryName) {
        if (!"OPENAI".equals(primaryName) && isOpenAiAvailable()) {
            return new ProviderChoice("OPENAI", openAiChatModelProvider.getObject());
        }
        if (!"GEMINI".equals(primaryName) && isGeminiAvailable()) {
            return new ProviderChoice("GEMINI", googleGenAiChatModelProvider.getObject());
        }
        return null;
    }

    private boolean isGeminiAvailable() {
        return aiProperties.isEnabled()
                && aiProperties.getProviders().getGemini().isEnabled()
                && googleGenAiChatModelProvider.getIfAvailable() != null;
    }

    private boolean isOpenAiAvailable() {
        return aiProperties.isEnabled()
                && aiProperties.getProviders().getOpenai().isEnabled()
                && openAiChatModelProvider.getIfAvailable() != null;
    }

    private ChatClient conversationalClient(ChatModel model, boolean cacheable) {
        ChatClient.Builder builder = ChatClient.builder(model)
                .defaultAdvisors(loggerAdvisor, MessageChatMemoryAdvisor.builder(chatMemory).build());
        applyRag(builder);
        applySemanticCache(builder, cacheable);
        return builder.build();
    }

    /**
     * Whether this query may be served from the semantic cache.
     * <p>
     * Classified per request rather than enabled globally: the cache is safe for a policy or facility
     * question and unsafe for anything personalized or live. A classification failure is treated as
     * <b>not cacheable</b>, so an unrecognised query is never shared between users.
     */
    private boolean isCacheable(String userMessage) {
        try {
            return semanticCacheScope.isCacheable(intentClassifier.classify(userMessage));
        } catch (Exception ex) {
            log.warn("Intent classification failed for caching decision; treating as non-cacheable: {}",
                    ex.getMessage());
            return false;
        }
    }

    private ChatClient structuredClient(ChatModel model) {
        return ChatClient.builder(model)
                .defaultAdvisors(loggerAdvisor)
                .build();
    }

    private void applyRag(ChatClient.Builder builder) {
        if (!aiProperties.getFeatures().isRagEnabled()) {
            return;
        }
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            return;
        }
        builder.defaultAdvisors(QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(SearchRequest.builder().topK(4).similarityThreshold(0.72).build())
                .build());
    }

    private void applySemanticCache(ChatClient.Builder builder, boolean cacheable) {
        if (!aiProperties.getFeatures().isSemanticCacheEnabled()) {
            return;
        }
        // The scope check is the security boundary: without it, a cache hit could return one
        // passenger's answer to another passenger's question.
        if (!cacheable) {
            return;
        }
        SemanticCacheAdvisor cacheAdvisor = semanticCacheAdvisorProvider.getIfAvailable();
        if (cacheAdvisor != null) {
            builder.defaultAdvisors(cacheAdvisor);
        }
    }

    /**
     * Public-safe availability summary. Reports only whether AI can currently serve a request,
     * never which provider, model or pipeline is in use — see {@link AiAvailabilityDto}.
     */
    public AiAvailabilityDto getAvailability() {
        boolean gemini = isGeminiAvailable();
        boolean openai = isOpenAiAvailable();
        boolean anyAvailable = gemini || openai;
        boolean anyEnabled = aiProperties.getProviders().getGemini().isEnabled()
                || aiProperties.getProviders().getOpenai().isEnabled();

        String status;
        if (anyAvailable) {
            status = "AVAILABLE";
        } else if (anyEnabled) {
            // Configured but unreachable/disabled at runtime: partial capability.
            status = "DEGRADED";
        } else {
            status = "UNAVAILABLE";
        }
        return new AiAvailabilityDto(anyAvailable, status);
    }

    public AiProviderStatusDto getProviderStatus() {
        ProviderChoice active = primaryProvider();
        String activeProvider = active != null ? active.name() : "NONE";
        String activeModel = switch (activeProvider) {
            case "GEMINI" -> geminiModel;
            case "OPENAI" -> openAiModel;
            default -> "none";
        };

        return new AiProviderStatusDto(
                activeProvider,
                activeModel,
                aiProperties.getProviders().getGemini().isEnabled(),
                isGeminiAvailable(),
                geminiModel,
                aiProperties.getProviders().getOpenai().isEnabled(),
                isOpenAiAvailable(),
                openAiModel,
                "Priority: Gemini (when both enabled) > OpenAI > graceful failure",
                Map.of(
                        "framework", "Spring AI 2.0 ChatClient & Advisors pipeline",
                        "memory", "MessageWindowChatMemory (JDBC-backed)",
                        "rag", aiProperties.getFeatures().isRagEnabled() ? "QuestionAnswerAdvisor + Qdrant VectorStore" : "disabled",
                        "semanticCache", aiProperties.getFeatures().isSemanticCacheEnabled() ? "Redis SemanticCacheAdvisor" : "disabled"
                )
        );
    }
}
