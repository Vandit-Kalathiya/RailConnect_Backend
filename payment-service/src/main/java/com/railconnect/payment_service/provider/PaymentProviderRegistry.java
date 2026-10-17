package com.railconnect.payment_service.provider;

import com.railconnect.payment_service.domain.PaymentProviderType;
import com.railconnect.payment_service.exception.ProviderUnavailableException;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Registry holding all available PaymentProvider implementations.
 */
@Component
public class PaymentProviderRegistry {

    private final Map<PaymentProviderType, PaymentProvider> providers = new EnumMap<>(PaymentProviderType.class);

    public PaymentProviderRegistry(List<PaymentProvider> providerList) {
        for (PaymentProvider provider : providerList) {
            providers.put(provider.getProviderType(), provider);
        }
    }

    /**
     * Resolves a provider by its type enum.
     */
    public PaymentProvider getProvider(PaymentProviderType providerType) {
        PaymentProvider provider = providers.get(providerType);
        if (provider == null) {
            throw new ProviderUnavailableException(providerType != null ? providerType.name() : "UNKNOWN",
                    "Payment provider not configured or unavailable: " + providerType);
        }
        return provider;
    }

    /**
     * Resolves a provider by its string code (case-insensitive).
     */
    public PaymentProvider getProvider(String providerCode) {
        PaymentProviderType type = PaymentProviderType.fromCode(providerCode);
        return getProvider(type);
    }

    /**
     * Gets all registered providers.
     */
    public Collection<PaymentProvider> getAllProviders() {
        return Collections.unmodifiableCollection(providers.values());
    }

    /**
     * Returns true if provider type is registered.
     */
    public boolean hasProvider(PaymentProviderType providerType) {
        return providers.containsKey(providerType);
    }
}
