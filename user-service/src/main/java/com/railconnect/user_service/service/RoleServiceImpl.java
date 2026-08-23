package com.railconnect.user_service.service;

import com.railconnect.common.event.auth.AuthEventType;
import com.railconnect.common.exception.DuplicateResourceException;
import com.railconnect.common.exception.ResourceNotFoundException;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthEventPublisher authEventPublisher;
    private final StringRedisTemplate redisTemplate;

    @Override
    @Transactional(readOnly = true)
    public List<RoleDto> getAllRoles() {
        return roleRepository.findAllByOrderByHierarchyLevelDesc().stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public RoleDto getRoleByName(String name) {
        Role role = roleRepository.findByName(name.toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", name));
        return mapToDto(role);
    }

    @Override
    @Transactional
    public RoleDto createRole(CreateRoleRequest request) {
        String normalizedName = request.getName().trim().toUpperCase();
        if (roleRepository.existsByName(normalizedName)) {
            throw new DuplicateResourceException("Role", "name", normalizedName);
        }

        Role role = new Role(
                UUID.randomUUID().toString(),
                normalizedName,
                request.getDescription(),
                request.getHierarchyLevel(),
                false
        );

        Role savedRole = roleRepository.save(role);
        log.info("Created new custom system role: '{}' (Hierarchy Level: {})", savedRole.getName(), savedRole.getHierarchyLevel());
        return mapToDto(savedRole);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getUserRoles(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        return user.getRoles().stream()
                .map(Role::getName)
                .sorted()
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    @CacheEvict(value = "users", key = "#userId")
    public UserDto updateUserRoles(String userId, AssignRolesRequest request, String adminUserId, String ipAddress, String userAgent) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        List<String> previousRoles = user.getRoles().stream().map(Role::getName).collect(Collectors.toList());
        Set<String> normalizedRequestedRoles = request.getRoles().stream()
                .map(String::trim)
                .map(String::toUpperCase)
                .collect(Collectors.toSet());

        // Invariant: Last Admin Protection
        boolean hadAdminRole = user.hasRole("ROLE_ADMIN");
        boolean willHaveAdminRole = normalizedRequestedRoles.contains("ROLE_ADMIN");

        if (hadAdminRole && !willHaveAdminRole) {
            long activeAdminCount = userRepository.countActiveAdmins();
            if (activeAdminCount <= 1) {
                throw new ValidationException("Cannot remove the administrator role from the last remaining active administrator account.");
            }
        }

        // Validate that all requested roles exist in catalog
        Set<Role> newRoles = new HashSet<>();
        for (String roleName : normalizedRequestedRoles) {
            Role role = roleRepository.findByName(roleName)
                    .orElseThrow(() -> new ResourceNotFoundException("Role", "name", roleName));
            newRoles.add(role);
        }

        // Apply new role set
        user.setRoles(newRoles);
        user.setUpdatedAt(Instant.now());
        User savedUser = userRepository.save(user);

        // Security Pipeline: Invalidate sessions & update Redis timestamp
        onUserRolesModified(savedUser, previousRoles, newRoles.stream().map(Role::getName).collect(Collectors.toList()), adminUserId, request.getReason(), ipAddress, userAgent);

        return mapUserToDto(savedUser);
    }

    @Override
    @Transactional
    @CacheEvict(value = "users", key = "#userId")
    public UserDto addRoleToUser(String userId, String roleName, String adminUserId, String ipAddress, String userAgent) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        String normalizedRoleName = roleName.trim().toUpperCase();
        Role role = roleRepository.findByName(normalizedRoleName)
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", normalizedRoleName));

        if (user.hasRole(normalizedRoleName)) {
            return mapUserToDto(user);
        }

        List<String> previousRoles = user.getRoles().stream().map(Role::getName).collect(Collectors.toList());
        user.addRole(role);
        user.setUpdatedAt(Instant.now());
        User savedUser = userRepository.save(user);

        onUserRolesModified(savedUser, previousRoles, savedUser.getRoles().stream().map(Role::getName).collect(Collectors.toList()), adminUserId, "Role granted: " + normalizedRoleName, ipAddress, userAgent);

        return mapUserToDto(savedUser);
    }

    @Override
    @Transactional
    @CacheEvict(value = "users", key = "#userId")
    public UserDto removeRoleFromUser(String userId, String roleName, String adminUserId, String ipAddress, String userAgent) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        String normalizedRoleName = roleName.trim().toUpperCase();
        Role role = roleRepository.findByName(normalizedRoleName)
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", normalizedRoleName));

        // Invariant: Last Admin Protection
        if ("ROLE_ADMIN".equalsIgnoreCase(normalizedRoleName) && user.hasRole("ROLE_ADMIN")) {
            long activeAdminCount = userRepository.countActiveAdmins();
            if (activeAdminCount <= 1) {
                throw new ValidationException("Cannot remove the administrator role from the last remaining active administrator account.");
            }
        }

        if (!user.hasRole(normalizedRoleName)) {
            return mapUserToDto(user);
        }

        List<String> previousRoles = user.getRoles().stream().map(Role::getName).collect(Collectors.toList());
        user.removeRole(role);
        user.setUpdatedAt(Instant.now());
        User savedUser = userRepository.save(user);

        onUserRolesModified(savedUser, previousRoles, savedUser.getRoles().stream().map(Role::getName).collect(Collectors.toList()), adminUserId, "Role revoked: " + normalizedRoleName, ipAddress, userAgent);

        return mapUserToDto(savedUser);
    }

    private void onUserRolesModified(User user, List<String> previousRoles, List<String> newRoles, String adminUserId, String reason, String ipAddress, String userAgent) {
        Instant now = Instant.now();

        // 1. Revoke active refresh tokens to force re-authentication with fresh JWT claims
        refreshTokenRepository.revokeAllForUser(user.getId(), now);

        // 2. Set user role update timestamp in Redis
        try {
            redisTemplate.opsForValue().set("user:roles_updated:" + user.getId(), String.valueOf(now.toEpochMilli()));
        } catch (Exception e) {
            log.warn("Failed to set Redis roles_updated timestamp for user {}: {}", user.getId(), e.getMessage());
        }

        // 3. Publish audit event to Kafka
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("previousRoles", previousRoles);
        metadata.put("newRoles", newRoles);
        metadata.put("modifiedByAdminId", adminUserId);
        metadata.put("reason", reason != null ? reason : "User roles updated");

        authEventPublisher.publishEvent(
                AuthEventType.USER_ROLES_UPDATED,
                user.getId(),
                user.getEmail(),
                user.getPhoneNumber(),
                ipAddress,
                userAgent,
                metadata
        );

        log.info(">> [SECURITY AUDIT] User '{}' ({}) roles modified by Admin '{}'. Prev: {}, New: {}",
                user.getEmail(), user.getId(), adminUserId, previousRoles, newRoles);
    }

    private RoleDto mapToDto(Role role) {
        return new RoleDto(
                role.getId(),
                role.getName(),
                role.getDescription(),
                role.getHierarchyLevel(),
                role.isSystemRole(),
                role.getCreatedAt()
        );
    }

    private UserDto mapUserToDto(User user) {
        List<String> roleNames = user.getRoles().stream()
                .map(Role::getName)
                .sorted()
                .collect(Collectors.toList());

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
                roleNames
        );
    }
}
