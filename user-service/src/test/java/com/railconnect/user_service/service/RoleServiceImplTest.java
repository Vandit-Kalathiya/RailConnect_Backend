package com.railconnect.user_service.service;

import com.railconnect.common.event.auth.AuthEventType;
import com.railconnect.common.exception.DuplicateResourceException;
import com.railconnect.common.exception.ValidationException;
import com.railconnect.user_service.auth.event.AuthEventPublisher;
import com.railconnect.user_service.dto.AssignRolesRequest;
import com.railconnect.user_service.dto.CreateRoleRequest;
import com.railconnect.user_service.dto.RoleDto;
import com.railconnect.user_service.dto.UserDto;
import com.railconnect.user_service.entity.Role;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.repository.RefreshTokenRepository;
import com.railconnect.user_service.repository.RoleRepository;
import com.railconnect.user_service.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoleServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private AuthEventPublisher authEventPublisher;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private RoleServiceImpl roleService;

    private Role roleAdmin;
    private Role roleUser;
    private Role roleOperator;
    private User adminUser;
    private User regularUser;

    @BeforeEach
    void setUp() {
        roleAdmin = new Role("role-admin-id", "ROLE_ADMIN", "Admin", 4, true);
        roleUser = new Role("role-user-id", "ROLE_USER", "Passenger", 0, true);
        roleOperator = new Role("role-operator-id", "ROLE_OPERATOR", "Operator", 3, true);

        adminUser = new User("admin-id", "admin@railconnect.com", "Admin User", "1234567890");
        adminUser.addRole(roleAdmin);
        adminUser.addRole(roleUser);

        regularUser = new User("user-id", "user@railconnect.com", "Regular User", "0987654321");
        regularUser.addRole(roleUser);
    }

    @Test
    void testGetAllRoles() {
        when(roleRepository.findAllByOrderByHierarchyLevelDesc()).thenReturn(List.of(roleAdmin, roleOperator, roleUser));

        List<RoleDto> result = roleService.getAllRoles();

        assertEquals(3, result.size());
        assertEquals("ROLE_ADMIN", result.get(0).getName());
        assertEquals(4, result.get(0).getHierarchyLevel());
    }

    @Test
    void testCreateRoleSuccess() {
        CreateRoleRequest request = new CreateRoleRequest("ROLE_INSPECTOR", "Ticket inspector", 2);
        when(roleRepository.existsByName("ROLE_INSPECTOR")).thenReturn(false);
        when(roleRepository.save(any(Role.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RoleDto result = roleService.createRole(request);

        assertNotNull(result);
        assertEquals("ROLE_INSPECTOR", result.getName());
        assertEquals(2, result.getHierarchyLevel());
        assertFalse(result.isSystemRole());
    }

    @Test
    void testCreateRoleDuplicateFails() {
        CreateRoleRequest request = new CreateRoleRequest("ROLE_ADMIN", "Admin duplicate", 4);
        when(roleRepository.existsByName("ROLE_ADMIN")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> roleService.createRole(request));
    }

    @Test
    void testAddRoleToUserSuccess() {
        when(userRepository.findById("user-id")).thenReturn(Optional.of(regularUser));
        when(roleRepository.findByName("ROLE_OPERATOR")).thenReturn(Optional.of(roleOperator));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        UserDto updated = roleService.addRoleToUser("user-id", "ROLE_OPERATOR", "admin-id", "127.0.0.1", "JUnit");

        assertNotNull(updated);
        assertTrue(updated.getRoles().contains("ROLE_OPERATOR"));
        verify(refreshTokenRepository).revokeAllForUser(eq("user-id"), any());
        verify(authEventPublisher).publishEvent(eq(AuthEventType.USER_ROLES_UPDATED), eq("user-id"), any(), any(), any(), any(), any());
    }

    @Test
    void testUpdateUserRolesBlocksDemotingLastAdmin() {
        when(userRepository.findById("admin-id")).thenReturn(Optional.of(adminUser));
        when(userRepository.countActiveAdmins()).thenReturn(1L);

        AssignRolesRequest request = new AssignRolesRequest(Set.of("ROLE_USER"));

        ValidationException ex = assertThrows(ValidationException.class,
                () -> roleService.updateUserRoles("admin-id", request, "admin-id", "127.0.0.1", "JUnit"));

        assertTrue(ex.getMessage().contains("Cannot remove the administrator role from the last remaining active administrator account"));
    }

    @Test
    void testUpdateUserRolesAllowsDemotingWhenMultipleAdminsExist() {
        when(userRepository.findById("admin-id")).thenReturn(Optional.of(adminUser));
        when(userRepository.countActiveAdmins()).thenReturn(2L);
        when(roleRepository.findByName("ROLE_USER")).thenReturn(Optional.of(roleUser));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AssignRolesRequest request = new AssignRolesRequest(Set.of("ROLE_USER"));
        UserDto result = roleService.updateUserRoles("admin-id", request, "other-admin-id", "127.0.0.1", "JUnit");

        assertNotNull(result);
        assertFalse(result.getRoles().contains("ROLE_ADMIN"));
        assertTrue(result.getRoles().contains("ROLE_USER"));
    }

    @Test
    void testRemoveAdminRoleBlocksWhenSoleAdmin() {
        when(userRepository.findById("admin-id")).thenReturn(Optional.of(adminUser));
        when(roleRepository.findByName("ROLE_ADMIN")).thenReturn(Optional.of(roleAdmin));
        when(userRepository.countActiveAdmins()).thenReturn(1L);

        ValidationException ex = assertThrows(ValidationException.class,
                () -> roleService.removeRoleFromUser("admin-id", "ROLE_ADMIN", "admin-id", "127.0.0.1", "JUnit"));

        assertTrue(ex.getMessage().contains("Cannot remove the administrator role"));
    }
}
