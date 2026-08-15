package com.railconnect.user_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.user_service.dto.UpdateUserPreferenceRequest;
import com.railconnect.user_service.dto.UserPreferenceDto;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.entity.UserPreference;
import com.railconnect.user_service.event.UserEventPublisher;
import com.railconnect.user_service.repository.UserPreferenceRepository;
import com.railconnect.user_service.repository.UserRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class UserPreferenceServiceImpl implements UserPreferenceService {

    private final UserPreferenceRepository preferenceRepository;
    private final UserRepository userRepository;
    private final UserEventPublisher eventPublisher;

    public UserPreferenceServiceImpl(UserPreferenceRepository preferenceRepository,
                                     UserRepository userRepository,
                                     UserEventPublisher eventPublisher) {
        this.preferenceRepository = preferenceRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "user_preferences", key = "#userId")
    public UserPreferenceDto getPreferenceByUserId(String userId) {
        UserPreference preference = preferenceRepository.findByUserId(userId)
                .orElseGet(() -> {
                    User user = userRepository.findById(userId)
                            .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
                    UserPreference newPref = new UserPreference(UUID.randomUUID().toString(), user);
                    return preferenceRepository.save(newPref);
                });

        return mapToDto(preference);
    }

    @Override
    @Transactional
    @CacheEvict(value = "user_preferences", key = "#userId")
    public UserPreferenceDto updatePreference(String userId, UpdateUserPreferenceRequest request) {
        UserPreference preference = preferenceRepository.findByUserId(userId)
                .orElseGet(() -> {
                    User user = userRepository.findById(userId)
                            .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
                    return new UserPreference(UUID.randomUUID().toString(), user);
                });

        if (request.getPreferredClass() != null) {
            preference.setPreferredClass(request.getPreferredClass());
        }
        if (request.getPreferredBerth() != null) {
            preference.setPreferredBerth(request.getPreferredBerth());
        }
        if (request.getPreferredLanguage() != null) {
            preference.setPreferredLanguage(request.getPreferredLanguage());
        }
        if (request.getEmailNotifications() != null) {
            preference.setEmailNotifications(request.getEmailNotifications());
        }
        if (request.getSmsNotifications() != null) {
            preference.setSmsNotifications(request.getSmsNotifications());
        }
        if (request.getPushNotifications() != null) {
            preference.setPushNotifications(request.getPushNotifications());
        }
        preference.setUpdatedAt(Instant.now());

        UserPreference saved = preferenceRepository.save(preference);
        UserPreferenceDto dto = mapToDto(saved);
        eventPublisher.publishPreferenceUpdated(userId, dto);

        return dto;
    }

    private UserPreferenceDto mapToDto(UserPreference preference) {
        return new UserPreferenceDto(
                preference.getId(),
                preference.getUser().getId(),
                preference.getPreferredClass(),
                preference.getPreferredBerth(),
                preference.getPreferredLanguage(),
                preference.isEmailNotifications(),
                preference.isSmsNotifications(),
                preference.isPushNotifications(),
                preference.getUpdatedAt()
        );
    }
}
