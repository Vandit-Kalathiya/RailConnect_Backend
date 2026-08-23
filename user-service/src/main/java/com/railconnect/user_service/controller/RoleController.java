package com.railconnect.user_service.controller;

import com.railconnect.common.annotation.RequireAdmin;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.user_service.dto.AssignRolesRequest;
import com.railconnect.user_service.dto.CreateRoleRequest;
import com.railconnect.user_service.dto.RoleDto;
import com.railconnect.user_service.dto.UserDto;
import com.railconnect.user_service.service.RoleService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @GetMapping("/roles")
    @RequireAdmin
    public ResponseEntity<ApiResponse<List<RoleDto>>> getAllRoles(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<RoleDto> roles = roleService.getAllRoles();
        return ResponseEntity.ok(ApiResponse.success(roles, "Roles retrieved successfully", correlationId));
    }

    @GetMapping("/roles/{name}")
    @RequireAdmin
    public ResponseEntity<ApiResponse<RoleDto>> getRoleByName(
            @PathVariable String name,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        RoleDto role = roleService.getRoleByName(name);
        return ResponseEntity.ok(ApiResponse.success(role, "Role details retrieved successfully", correlationId));
    }

    @PostMapping("/roles")
    @RequireAdmin
    public ResponseEntity<ApiResponse<RoleDto>> createRole(
            @Valid @RequestBody CreateRoleRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        RoleDto createdRole = roleService.createRole(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(createdRole, "Custom role created successfully", correlationId));
    }

    @GetMapping("/users/{userId}/roles")
    public ResponseEntity<ApiResponse<List<String>>> getUserRoles(
            @PathVariable String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        List<String> roles = roleService.getUserRoles(userId);
        return ResponseEntity.ok(ApiResponse.success(roles, "User roles retrieved successfully", correlationId));
    }

    @PutMapping("/users/{userId}/roles")
    @RequireAdmin
    public ResponseEntity<ApiResponse<UserDto>> updateUserRoles(
            @PathVariable String userId,
            @Valid @RequestBody AssignRolesRequest request,
            HttpServletRequest servletRequest,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String adminUserId = UserContext.getUserId();
        String ipAddress = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");

        UserDto updatedUser = roleService.updateUserRoles(userId, request, adminUserId, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(updatedUser, "User roles updated successfully", correlationId));
    }

    @PostMapping("/users/{userId}/roles/{roleName}")
    @RequireAdmin
    public ResponseEntity<ApiResponse<UserDto>> addRoleToUser(
            @PathVariable String userId,
            @PathVariable String roleName,
            HttpServletRequest servletRequest,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String adminUserId = UserContext.getUserId();
        String ipAddress = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");

        UserDto updatedUser = roleService.addRoleToUser(userId, roleName, adminUserId, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(updatedUser, "Role '" + roleName + "' granted to user successfully", correlationId));
    }

    @DeleteMapping("/users/{userId}/roles/{roleName}")
    @RequireAdmin
    public ResponseEntity<ApiResponse<UserDto>> removeRoleFromUser(
            @PathVariable String userId,
            @PathVariable String roleName,
            HttpServletRequest servletRequest,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String adminUserId = UserContext.getUserId();
        String ipAddress = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");

        UserDto updatedUser = roleService.removeRoleFromUser(userId, roleName, adminUserId, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(updatedUser, "Role '" + roleName + "' revoked from user successfully", correlationId));
    }
}
