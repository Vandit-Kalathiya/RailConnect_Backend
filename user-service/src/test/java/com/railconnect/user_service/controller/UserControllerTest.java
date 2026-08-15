package com.railconnect.user_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.exception.GlobalExceptionHandler;
import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.user_service.dto.CreateUserRequest;
import com.railconnect.user_service.dto.UserDto;
import com.railconnect.user_service.service.UserService;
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
    void testGetUserByIdNotFound() throws Exception {
        when(userService.getUserById(eq("missing-id")))
                .thenThrow(new ResourceNotFoundException("User", "id", "missing-id"));

        mockMvc.perform(get("/api/v1/users/missing-id"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }
}
