package com.railconnect.user_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.user_service.dto.CreateEmergencyContactRequest;
import com.railconnect.user_service.dto.EmergencyContactDto;
import com.railconnect.user_service.entity.EmergencyContact;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.repository.EmergencyContactRepository;
import com.railconnect.user_service.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class EmergencyContactServiceImpl implements EmergencyContactService {

    private final EmergencyContactRepository contactRepository;
    private final UserRepository userRepository;

    public EmergencyContactServiceImpl(EmergencyContactRepository contactRepository, UserRepository userRepository) {
        this.contactRepository = contactRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public EmergencyContactDto addEmergencyContact(String userId, CreateEmergencyContactRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        EmergencyContact contact = new EmergencyContact(
                UUID.randomUUID().toString(),
                user,
                request.getName(),
                request.getRelationship(),
                request.getPhoneNumber(),
                request.getEmail()
        );

        return mapToDto(contactRepository.save(contact));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmergencyContactDto> getEmergencyContactsByUserId(String userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User", "id", userId);
        }
        return contactRepository.findByUserId(userId).stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public EmergencyContactDto getEmergencyContactById(String userId, String contactId) {
        EmergencyContact contact = contactRepository.findByIdAndUserId(contactId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("EmergencyContact", "id", contactId));
        return mapToDto(contact);
    }

    @Override
    @Transactional
    public void deleteEmergencyContact(String userId, String contactId) {
        EmergencyContact contact = contactRepository.findByIdAndUserId(contactId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("EmergencyContact", "id", contactId));
        contactRepository.delete(contact);
    }

    private EmergencyContactDto mapToDto(EmergencyContact contact) {
        return new EmergencyContactDto(
                contact.getId(),
                contact.getUser().getId(),
                contact.getName(),
                contact.getRelationship(),
                contact.getPhoneNumber(),
                contact.getEmail(),
                contact.getCreatedAt()
        );
    }
}
