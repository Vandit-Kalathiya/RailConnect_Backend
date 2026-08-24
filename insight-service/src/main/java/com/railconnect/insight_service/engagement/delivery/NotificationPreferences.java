package com.railconnect.insight_service.engagement.delivery;

import com.railconnect.insight_service.engagement.trigger.TriggerType;

import java.util.Set;

/**
 * Minimal projection of User Service's notification preferences (26) - read, never duplicated
 * as the authoritative store.
 */
public record NotificationPreferences(boolean recommendationsEnabled, Set<TriggerType> optedOutCategories,
                                       Channel preferredChannel, boolean pushEnabled, boolean emailEnabled, boolean smsEnabled) {

    public static NotificationPreferences allowAllDefault() {
        return new NotificationPreferences(true, Set.of(), Channel.IN_APP, true, true, false);
    }

    public boolean allows(TriggerType category) {
        return recommendationsEnabled && !optedOutCategories.contains(category);
    }
}
