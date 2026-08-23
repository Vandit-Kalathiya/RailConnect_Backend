package com.railconnect.user_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.exception.GlobalExceptionHandler;
import com.railconnect.user_service.dto.AssignRolesRequest;
import com.railconnect.user_service.dto.CreateRoleRequest;
import com.railconnect.user_service.dto.RoleDto;
import com.railconnect.user_service.dto.UserDto;
import com.railconnect.user_service.service.RoleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class RoleControllerTest {

    private MockMvc mockMvc;

    @Mock
    private RoleService roleService;

    @InjectMocks
    private RoleController roleController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(roleController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void testGetAllRolesReturnsOk() throws Exception {
        RoleDto roleDto = new RoleDto("r-1", "ROLE_ADMIN", "Admin role", 4, true, Instant.now());
        when(roleService.getAllRoles()).thenReturn(List.of(roleDto));

        mockMvc.perform(get("/api/v1/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].name").value("ROLE_ADMIN"));
    }

    @Test
    void testCreateRoleReturnsCreated() throws Exception {
        CreateRoleRequest request = new CreateRoleRequest("ROLE_INSPECTOR", "Inspector", 2);
        RoleDto createdRole = new RoleDto("r-2", "ROLE_INSPECTOR", "Inspector", 2, false, Instant.now());
        when(roleService.createRole(any(CreateRoleRequest.class))).thenReturn(createdRole);

        mockMvc.perform(post("/api/v1/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("ROLE_INSPECTOR"));
    }

    @Test
    void testGetUserRolesOwnerAllowed() throws Exception {
        UserContext.set("target-user-id", "user@railconnect.com", List.of("ROLE_USER"), true);
        when(roleService.getUserRoles("target-user-id")).thenReturn(List.of("ROLE_USER"));

        mockMvc.perform(get("/api/v1/users/target-user-id/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0]").value("ROLE_USER"));
    }

    @Test
    void testUpdateUserRolesSuccess() throws Exception {
        UserContext.set("admin-user-id", "admin@railconnect.com", List.of("ROLE_ADMIN"), true);

        AssignRolesRequest request = new AssignRolesRequest(Set.of("ROLE_OPERATOR", "ROLE_USER"), "Promoted to operator");
        UserDto updatedUser = new UserDto("target-user-id", "operator@railconnect.com", "Operator", "1234567890", null, null, null, 0, Instant.now(), Instant.now(), List.of("ROLE_OPERATOR", "ROLE_USER"));

        when(roleService.updateUserRoles(eq("target-user-id"), any(AssignRolesRequest.class), eq("admin-user-id"), any(), any()))
                .thenReturn(updatedUser);

        mockMvc.perform(put("/api/v1/users/target-user-id/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.roles[0]").value("ROLE_OPERATOR"));
    }
}
