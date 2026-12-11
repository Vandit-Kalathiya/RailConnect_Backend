package com.railconnect.user_service.service;

import com.railconnect.common.exception.DuplicateResourceException;
import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.user_service.dto.CreateUserRequest;
import com.railconnect.user_service.dto.UpdateUserRequest;
import com.railconnect.user_service.dto.UserDto;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.entity.UserPreference;
import com.railconnect.user_service.event.UserEventPublisher;
import com.railconnect.user_service.repository.UserPreferenceRepository;
import com.railconnect.user_service.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserPreferenceRepository preferenceRepository;

    @Mock
    private UserEventPublisher eventPublisher;

    @InjectMocks
    private UserServiceImpl userService;

    private User sampleUser;

    @BeforeEach
    void setUp() {
        sampleUser = new User("user-123", "alice@railconnect.com", "Alice Smith", "1234567890");
    }

    @Test
    void testCreateUserSuccess() {
        CreateUserRequest request = new CreateUserRequest("alice@railconnect.com", "Alice Smith", "1234567890");
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);
        when(preferenceRepository.save(any(UserPreference.class))).thenReturn(new UserPreference("pref-1", sampleUser));

        UserDto created = userService.createUser(request);

        assertNotNull(created);
        assertEquals("alice@railconnect.com", created.getEmail());
        assertEquals("Alice Smith", created.getFullName());
        verify(eventPublisher, times(1)).publishUserCreated(eq("user-123"), any());
    }

    @Test
    void testCreateUserDuplicateEmailThrowsException() {
        CreateUserRequest request = new CreateUserRequest("alice@railconnect.com", "Alice Smith", "1234567890");
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> userService.createUser(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testGetUserByIdSuccess() {
        when(userRepository.findById("user-123")).thenReturn(Optional.of(sampleUser));

        UserDto found = userService.getUserById("user-123");

        assertNotNull(found);
        assertEquals("user-123", found.getId());
        assertEquals("Alice Smith", found.getFullName());
    }

    @Test
    void testGetUserByIdNotFoundThrowsException() {
        when(userRepository.findById("non-existent")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> userService.getUserById("non-existent"));
    }

    @Test
    void testUpdateUserSuccess() {
        when(userRepository.findById("user-123")).thenReturn(Optional.of(sampleUser));
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        UpdateUserRequest updateRequest = new UpdateUserRequest("Alice Updated", "9876543210", null, null, null);
        UserDto updated = userService.updateUser("user-123", updateRequest);

        assertNotNull(updated);
        verify(eventPublisher, times(1)).publishUserUpdated(eq("user-123"), any());
    }

    @Test
    void testDeleteUserDeletesAndPublishesUserDeletedEvent() {
        when(userRepository.findById("user-123")).thenReturn(Optional.of(sampleUser));

        userService.deleteUser("user-123");

        verify(userRepository, times(1)).deleteById("user-123");
        verify(eventPublisher, times(1)).publishUserDeleted(eq("user-123"), any());
    }
}
