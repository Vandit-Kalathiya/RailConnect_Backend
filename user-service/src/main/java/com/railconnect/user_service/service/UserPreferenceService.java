package com.railconnect.user_service.service;

import com.railconnect.user_service.dto.UpdateUserPreferenceRequest;
import com.railconnect.user_service.dto.UserPreferenceDto;

public interface UserPreferenceService {
    UserPreferenceDto getPreferenceByUserId(String userId);
    UserPreferenceDto updatePreference(String userId, UpdateUserPreferenceRequest request);
}
