package com.railconnect.user_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.exception.GlobalExceptionHandler;
import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.user_service.dto.CreateUserRequest;
import com.railconnect.user_service.dto.UserDto;
import com.railconnect.user_service.service.UserService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    private MockMvc mockMvc;

    @Mock
    private UserService userService;

    @InjectMocks
    private UserController userController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(userController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void testCreateUserSuccess() throws Exception {
        CreateUserRequest request = new CreateUserRequest("test@railconnect.com", "John Doe", "1234567890");
        UserDto responseDto = new UserDto("user-1", "test@railconnect.com", "John Doe", "1234567890", null, null, null, 0, Instant.now(), Instant.now());

        when(userService.createUser(any(CreateUserRequest.class))).thenReturn(responseDto);

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("test@railconnect.com"))
                .andExpect(jsonPath("$.data.fullName").value("John Doe"));
    }

    @Test
    void testGetUserByIdNotFoundWhenOwner() throws Exception {
        UserContext.set("missing-id", "test@railconnect.com", List.of("ROLE_USER"), true);

        when(userService.getUserById(eq("missing-id")))
                .thenThrow(new ResourceNotFoundException("User", "id", "missing-id"));

        mockMvc.perform(get("/api/v1/users/missing-id"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void testGetUserByIdUnauthorizedWhenNoAuth() throws Exception {
        UserContext.clear();

        mockMvc.perform(get("/api/v1/users/some-id"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void testGetUserByIdForbiddenWhenDifferentUser() throws Exception {
        UserContext.set("other-user-id", "other@railconnect.com", List.of("ROLE_USER"), true);

        mockMvc.perform(get("/api/v1/users/target-user-id"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void testGetUserByIdAllowedWhenAdmin() throws Exception {
        UserContext.set("admin-user-id", "admin@railconnect.com", List.of("ROLE_ADMIN"), true);
        UserDto responseDto = new UserDto("target-user-id", "target@railconnect.com", "Target User", "1234567890", null, null, null, 0, Instant.now(), Instant.now());

        when(userService.getUserById(eq("target-user-id"))).thenReturn(responseDto);

        mockMvc.perform(get("/api/v1/users/target-user-id"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value("target-user-id"));
    }
}

