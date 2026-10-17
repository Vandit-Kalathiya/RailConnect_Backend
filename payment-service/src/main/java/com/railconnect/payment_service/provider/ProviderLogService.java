package com.railconnect.payment_service.provider;

import com.railconnect.payment_service.entity.ProviderLog;
import com.railconnect.payment_service.repository.ProviderLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Service to record sanitized provider audit logs in an isolated transaction.
 */
@Service
public class ProviderLogService {

    private static final Logger log = LoggerFactory.getLogger(ProviderLogService.class);

    private final ProviderLogRepository providerLogRepository;
    private final PayloadSanitizer payloadSanitizer;

    public ProviderLogService(ProviderLogRepository providerLogRepository,
                              PayloadSanitizer payloadSanitizer) {
        this.providerLogRepository = providerLogRepository;
        this.payloadSanitizer = payloadSanitizer;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logCall(String provider,
                        String endpoint,
                        String httpMethod,
                        int httpStatusCode,
                        Map<String, Object> requestPayload,
                        Map<String, Object> responsePayload,
                        long latencyMs,
                        boolean success,
                        String errorMessage,
                        String transactionId,
                        String refundId) {
        try {
            ProviderLog entry = new ProviderLog();
            entry.setId(UUID.randomUUID().toString());
            entry.setProvider(provider);
            entry.setEndpoint(endpoint);
            entry.setHttpMethod(httpMethod);
            entry.setHttpStatusCode(httpStatusCode);
            entry.setRequestPayload(payloadSanitizer.sanitize(requestPayload));
            entry.setResponsePayload(payloadSanitizer.sanitize(responsePayload));
            entry.setLatencyMs(latencyMs);
            entry.setSuccess(success);
            entry.setErrorMessage(errorMessage);
            entry.setTransactionId(transactionId);
            entry.setRefundId(refundId);

            providerLogRepository.saveAndFlush(entry);
        } catch (Exception ex) {
            log.error("Failed to persist provider audit log for provider {}: {}", provider, ex.getMessage());
        }
    }
}
