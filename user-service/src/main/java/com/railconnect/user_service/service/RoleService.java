package com.railconnect.user_service.service;

import com.railconnect.user_service.dto.AssignRolesRequest;
import com.railconnect.user_service.dto.CreateRoleRequest;
import com.railconnect.user_service.dto.RoleDto;
import com.railconnect.user_service.dto.UserDto;

import java.util.List;

public interface RoleService {

    List<RoleDto> getAllRoles();

    RoleDto getRoleByName(String name);

    RoleDto createRole(CreateRoleRequest request);

    List<String> getUserRoles(String userId);

    UserDto updateUserRoles(String userId, AssignRolesRequest request, String adminUserId, String ipAddress, String userAgent);

    UserDto addRoleToUser(String userId, String roleName, String adminUserId, String ipAddress, String userAgent);

    UserDto removeRoleFromUser(String userId, String roleName, String adminUserId, String ipAddress, String userAgent);
}
