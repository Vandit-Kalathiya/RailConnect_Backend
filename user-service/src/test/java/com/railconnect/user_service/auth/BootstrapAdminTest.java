package com.railconnect.user_service.auth;

import com.railconnect.common.event.auth.AuthEventType;
import com.railconnect.common.exception.UnauthorizedException;
import com.railconnect.common.exception.ValidationException;
import com.railconnect.user_service.auth.dto.AuthResponse;
import com.railconnect.user_service.auth.dto.BootstrapAdminRequest;
import com.railconnect.user_service.auth.event.AuthEventPublisher;
import com.railconnect.user_service.auth.service.AuthServiceImpl;
import com.railconnect.user_service.entity.RefreshToken;
import com.railconnect.user_service.entity.Role;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.repository.RefreshTokenRepository;
import com.railconnect.user_service.repository.RoleRepository;
import com.railconnect.user_service.repository.UserRepository;
import com.railconnect.user_service.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BootstrapAdminTest {

    private static final String TEST_MASTER_KEY = "test-bootstrap-master-key-xyz-2026";

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private AuthEventPublisher authEventPublisher;

    @InjectMocks
    private AuthServiceImpl authService;

    private User targetUser;
    private Role adminRole;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "configuredMasterKey", TEST_MASTER_KEY);
        targetUser = new User("user-1", "founder@railconnect.com", "System Founder", "+919876543210");
        adminRole = new Role("role-admin", "ROLE_ADMIN", "Admin", 4, true);
    }

    @Test
    void testBootstrapAdminSuccessWhenZeroAdmins() {
        when(userRepository.countActiveAdmins()).thenReturn(0L);
        when(userRepository.findByEmail("founder@railconnect.com")).thenReturn(Optional.of(targetUser));
        when(roleRepository.findByName("ROLE_ADMIN")).thenReturn(Optional.of(adminRole));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtTokenProvider.generateAccessToken(any(), any(), any(), anyBoolean(), anyBoolean(), anyBoolean()))
                .thenReturn("mock-access-token");
        when(jwtTokenProvider.getAccessTokenTtlMs()).thenReturn(3600000L);

        BootstrapAdminRequest request = new BootstrapAdminRequest("founder@railconnect.com", TEST_MASTER_KEY);

        AuthResponse response = authService.bootstrapFirstAdmin(request, "127.0.0.1", "JUnit");

        assertNotNull(response);
        assertEquals("mock-access-token", response.getAccessToken());
        assertTrue(response.getRoles().contains("ROLE_ADMIN"));
        verify(authEventPublisher).publishEvent(eq(AuthEventType.ADMIN_BOOTSTRAPPED), eq("user-1"), any(), any(), any(), any(), any());
    }

    @Test
    void testBootstrapAdminBlockedWhenAdminAlreadyExists() {
        when(userRepository.countActiveAdmins()).thenReturn(1L);

        BootstrapAdminRequest request = new BootstrapAdminRequest("founder@railconnect.com", TEST_MASTER_KEY);

        ValidationException ex = assertThrows(ValidationException.class,
                () -> authService.bootstrapFirstAdmin(request, "127.0.0.1", "JUnit"));

        assertTrue(ex.getMessage().contains("Bootstrap is not allowed: The system already has active administrator accounts"));
    }

    @Test
    void testBootstrapAdminFailsWithInvalidMasterKey() {
        when(userRepository.countActiveAdmins()).thenReturn(0L);

        BootstrapAdminRequest request = new BootstrapAdminRequest("founder@railconnect.com", "wrong-master-key");

        UnauthorizedException ex = assertThrows(UnauthorizedException.class,
                () -> authService.bootstrapFirstAdmin(request, "127.0.0.1", "JUnit"));

        assertEquals("Invalid bootstrap master key", ex.getMessage());
    }
}
