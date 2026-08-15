package com.railconnect.api_gateway.controller;

import com.railconnect.api_gateway.dto.AuthRequest;
import com.railconnect.api_gateway.dto.AuthResponse;
import com.railconnect.api_gateway.util.JwtUtils;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final JwtUtils jwtUtils;

    public AuthController(JwtUtils jwtUtils) {
        this.jwtUtils = jwtUtils;
    }

    @PostMapping("/token")
    public Mono<ResponseEntity<ApiResponse<AuthResponse>>> generateToken(
            @RequestBody AuthRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {

        String userId = request.getUserId() != null && !request.getUserId().isBlank()
                ? request.getUserId()
                : UUID.randomUUID().toString();

        String email = request.getEmail() != null && !request.getEmail().isBlank()
                ? request.getEmail()
                : "user@railconnect.com";

        List<String> roles = request.getRoles() != null && !request.getRoles().isEmpty()
                ? request.getRoles()
                : List.of(SecurityConstants.ROLE_USER);

        String token = jwtUtils.generateToken(userId, email, roles);
        AuthResponse authResponse = new AuthResponse(token, userId, email, roles, 86400000L);

        return Mono.just(ResponseEntity.ok(
                ApiResponse.success(authResponse, "JWT token generated successfully", correlationId)
        ));
    }
}
