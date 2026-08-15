package com.railconnect.user_service.service;

import com.railconnect.user_service.dto.CreateEmergencyContactRequest;
import com.railconnect.user_service.dto.EmergencyContactDto;

import java.util.List;

public interface EmergencyContactService {
    EmergencyContactDto addEmergencyContact(String userId, CreateEmergencyContactRequest request);
    List<EmergencyContactDto> getEmergencyContactsByUserId(String userId);
    EmergencyContactDto getEmergencyContactById(String userId, String contactId);
    void deleteEmergencyContact(String userId, String contactId);
}
