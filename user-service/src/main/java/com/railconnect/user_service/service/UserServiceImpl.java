package com.railconnect.user_service.service;

import com.railconnect.common.event.user.UserDeletedEvent;
import com.railconnect.common.exception.DuplicateResourceException;
import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.common.exception.ValidationException;
import com.railconnect.user_service.dto.CreateUserRequest;
import com.railconnect.user_service.dto.UpdateUserRequest;
import com.railconnect.user_service.dto.UserDto;
import com.railconnect.user_service.entity.Role;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.entity.UserPreference;
import com.railconnect.user_service.event.UserEventPublisher;
import com.railconnect.user_service.repository.UserPreferenceRepository;
import com.railconnect.user_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserPreferenceRepository preferenceRepository;
    private final UserEventPublisher eventPublisher;

    @Override
    @Transactional
    public UserDto createUser(CreateUserRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateResourceException("User", "email", request.getEmail());
        }

        String userId = request.getId() != null && !request.getId().isBlank()
                ? request.getId()
                : UUID.randomUUID().toString();

        User user = new User(userId, request.getEmail(), request.getFullName(), request.getPhoneNumber());
        user.setProfilePictureUrl(request.getProfilePictureUrl());
        user.setDateOfBirth(request.getDateOfBirth());
        user.setGender(request.getGender());

        User savedUser = userRepository.save(user);

        // Initialize default preferences
        UserPreference preference = new UserPreference(UUID.randomUUID().toString(), savedUser);
        preferenceRepository.save(preference);

        UserDto userDto = mapToDto(savedUser);
        eventPublisher.publishUserCreated(savedUser.getId(), userDto);

        return userDto;
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "users", key = "#id")
    public UserDto getUserById(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        return mapToDto(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDto getUserByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        return mapToDto(user);
    }

    @Override
    @Transactional
    @CacheEvict(value = "users", key = "#id")
    public UserDto updateUser(String id, UpdateUserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        if (request.getFullName() != null) {
            user.setFullName(request.getFullName());
        }
        if (request.getPhoneNumber() != null) {
            user.setPhoneNumber(request.getPhoneNumber());
        }
        if (request.getProfilePictureUrl() != null) {
            user.setProfilePictureUrl(request.getProfilePictureUrl());
        }
        if (request.getDateOfBirth() != null) {
            user.setDateOfBirth(request.getDateOfBirth());
        }
        if (request.getGender() != null) {
            user.setGender(request.getGender());
        }
        user.setUpdatedAt(Instant.now());

        User updatedUser = userRepository.save(user);
        UserDto userDto = mapToDto(updatedUser);
        eventPublisher.publishUserUpdated(updatedUser.getId(), userDto);

        return userDto;
    }

    @Override
    @Transactional
    @CacheEvict(value = "users", key = "#id")
    public UserDto updateProfilePicture(String id, String profilePictureUrl) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        user.setProfilePictureUrl(profilePictureUrl);
        user.setUpdatedAt(Instant.now());

        User updatedUser = userRepository.save(user);
        return mapToDto(updatedUser);
    }

    @Override
    @Transactional
    @CacheEvict(value = "users", key = "#id")
    public void deleteUser(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        if (user.hasRole("ROLE_ADMIN")) {
            long activeAdminCount = userRepository.countActiveAdmins();
            if (activeAdminCount <= 1) {
                throw new ValidationException("Cannot delete the last remaining active administrator account.");
            }
        }

        String email = user.getEmail();
        userRepository.deleteById(id);

        UserDeletedEvent deletedEvent = new UserDeletedEvent(id, email, Instant.now());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    eventPublisher.publishUserDeleted(id, deletedEvent);
                }
            });
        } else {
            eventPublisher.publishUserDeleted(id, deletedEvent);
        }
    }

    private UserDto mapToDto(User user) {
        List<String> roles = user.getRoles() != null
                ? user.getRoles().stream().map(Role::getName).sorted().collect(Collectors.toList())
                : Collections.emptyList();

        return new UserDto(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhoneNumber(),
                user.getProfilePictureUrl(),
                user.getDateOfBirth(),
                user.getGender(),
                user.getTotalBookings(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                roles
        );
    }
}
