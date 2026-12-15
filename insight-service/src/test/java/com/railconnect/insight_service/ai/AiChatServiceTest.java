package com.railconnect.insight_service.ai;

import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.dto.AiProviderStatusDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.ai.chat.cache.semantic.SemanticCacheAdvisor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the RailConnect provider-precedence business rule and graceful-failure behaviour
 * of {@link AiChatService}, independent of any real OpenAI/Gemini network calls.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AiChatServiceTest {

    @Mock
    private OpenAiChatModel openAiChatModel;
    @Mock
    private GoogleGenAiChatModel googleGenAiChatModel;

    private AiProperties aiProperties;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        when(openAiChatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().build());
        when(googleGenAiChatModel.getOptions()).thenReturn(GoogleGenAiChatOptions.builder().build());
    }

    private AiChatService service(ObjectProvider<OpenAiChatModel> openAi, ObjectProvider<GoogleGenAiChatModel> gemini) {
        return new AiChatService(
                aiProperties,
                openAi,
                gemini,
                MessageWindowChatMemory.builder().build(),
                emptyProvider(),
                emptySemanticCacheProvider(),
                new com.railconnect.insight_service.ai.tools.ToolCallerContext(),
                new com.railconnect.insight_service.ai.rag.SemanticCacheScope(),
                new com.railconnect.insight_service.ai.policy.AiIntentClassifier(),
                "gemini-3.5-flash",
                "gpt-4o-mini");
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<VectorStore> emptyProvider() {
        ObjectProvider<VectorStore> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<SemanticCacheAdvisor> emptySemanticCacheProvider() {
        ObjectProvider<SemanticCacheAdvisor> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<OpenAiChatModel> openAiProvider(OpenAiChatModel model) {
        ObjectProvider<OpenAiChatModel> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(model);
        when(provider.getObject()).thenReturn(model);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<GoogleGenAiChatModel> geminiProvider(GoogleGenAiChatModel model) {
        ObjectProvider<GoogleGenAiChatModel> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(model);
        when(provider.getObject()).thenReturn(model);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> absentProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private static ChatResponse reply(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    @Test
    void bothProvidersEnabled_geminiTakesPriority() {
        when(googleGenAiChatModel.call(any(Prompt.class))).thenReturn(reply("from gemini"));

        AiChatService service = service(openAiProvider(openAiChatModel), geminiProvider(googleGenAiChatModel));
        AiProviderStatusDto status = service.getProviderStatus();

        assertEquals("GEMINI", status.getActiveProvider());
        assertEquals("from gemini", service.chat("c1", "hello"));
    }

    @Test
    void onlyOpenAiEnabled_usesOpenAi() {
        aiProperties.getProviders().getGemini().setEnabled(false);
        when(openAiChatModel.call(any(Prompt.class))).thenReturn(reply("from openai"));

        AiChatService service = service(openAiProvider(openAiChatModel), absentProvider());
        AiProviderStatusDto status = service.getProviderStatus();

        assertEquals("OPENAI", status.getActiveProvider());
        assertEquals("from openai", service.chat("c1", "hello"));
    }

    @Test
    void onlyGeminiEnabled_usesGemini() {
        aiProperties.getProviders().getOpenai().setEnabled(false);
        when(googleGenAiChatModel.call(any(Prompt.class))).thenReturn(reply("from gemini"));

        AiChatService service = service(absentProvider(), geminiProvider(googleGenAiChatModel));
        assertEquals("GEMINI", service.getProviderStatus().getActiveProvider());
    }

    @Test
    void neitherProviderEnabled_throwsAiUnavailable() {
        aiProperties.getProviders().getOpenai().setEnabled(false);
        aiProperties.getProviders().getGemini().setEnabled(false);

        AiChatService service = service(absentProvider(), absentProvider());

        assertEquals("NONE", service.getProviderStatus().getActiveProvider());
        assertThrows(AiUnavailableException.class, () -> service.chat("c1", "hello"));
    }

    @Test
    void transientPrimaryFailure_fallsBackToSecondary() {
        // A connection failure is retryable, so the fallback provider is attempted.
        when(googleGenAiChatModel.call(any(Prompt.class)))
                .thenThrow(new org.springframework.web.client.ResourceAccessException("connection reset"));
        when(openAiChatModel.call(any(Prompt.class))).thenReturn(reply("from openai fallback"));

        AiChatService service = service(openAiProvider(openAiChatModel), geminiProvider(googleGenAiChatModel));

        assertEquals("from openai fallback", service.chat("c1", "hello"));
    }

    @Test
    void nonRetryablePrimaryFailure_doesNotFailOverAndSurfacesTheRealCause() {
        // An invalid key or malformed request fails identically on the other provider, so the
        // call must fail fast with the original cause rather than masking it as an outage.
        when(googleGenAiChatModel.call(any(Prompt.class)))
                .thenThrow(new org.springframework.web.client.HttpClientErrorException(
                        org.springframework.http.HttpStatus.UNAUTHORIZED, "401 Unauthorized"));

        AiChatService service = service(openAiProvider(openAiChatModel), geminiProvider(googleGenAiChatModel));

        AiUnavailableException ex = assertThrows(AiUnavailableException.class,
                () -> service.chat("c1", "hello"));
        assertTrue(ex.getMessage().contains("rejected the request"),
                "the error must identify a rejected request, not a provider outage: " + ex.getMessage());
        assertNotNull(ex.getCause(), "the original cause must be preserved");
        verify(openAiChatModel, never()).call(any(Prompt.class));
    }

    @Test
    void toCleanPlainText_stripsMarkdownAndFormatsBullets() {
        String raw = "### Tatkal Rules\n- **AC Quota:** Opens at **10:00 AM IST**.\n* `SL` opens at 11:00 AM.";
        String cleaned = AiChatService.toCleanPlainText(raw);

        assertEquals("Tatkal Rules\n• AC Quota: Opens at 10:00 AM IST.\n• SL opens at 11:00 AM.", cleaned);
    }
}
