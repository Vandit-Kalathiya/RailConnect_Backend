package com.railconnect.user_service.event;

public interface UserEventPublisher {
    void publishUserCreated(String userId, Object payload);
    void publishUserUpdated(String userId, Object payload);
    void publishPassengerAdded(String userId, Object payload);
    void publishPreferenceUpdated(String userId, Object payload);
    void publishUserDeleted(String userId, Object payload);
}
