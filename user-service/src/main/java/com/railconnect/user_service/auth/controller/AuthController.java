package com.railconnect.user_service.auth.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.user_service.auth.dto.AuthResponse;
import com.railconnect.user_service.auth.dto.DisableMfaRequest;
import com.railconnect.user_service.auth.dto.ForgotPasswordRequest;
import com.railconnect.user_service.auth.dto.LoginRequest;
import com.railconnect.user_service.auth.dto.MfaConfirmRequest;
import com.railconnect.user_service.auth.dto.MfaSetupResponse;
import com.railconnect.user_service.auth.dto.MfaVerifyRequest;
import com.railconnect.user_service.auth.dto.OtpRequest;
import com.railconnect.user_service.auth.dto.OtpVerifyRequest;
import com.railconnect.user_service.auth.dto.RefreshTokenRequest;
import com.railconnect.user_service.auth.dto.RegisterRequest;
import com.railconnect.user_service.auth.dto.ResetPasswordRequest;
import com.railconnect.user_service.auth.dto.SessionDto;
import com.railconnect.user_service.auth.service.AuthService;
import com.railconnect.user_service.dto.UserDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.exception.UnauthorizedException;
import com.railconnect.user_service.auth.dto.BootstrapAdminRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register/send-code")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendRegistrationCode(
            @Valid @RequestBody OtpRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        Map<String, Object> response = authService.sendRegistrationCode(request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(response, "Verification code sent successfully", correlationId));
    }

    @PostMapping("/register/verify-code")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyRegistrationCode(
            @Valid @RequestBody OtpVerifyRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        Map<String, Object> response = authService.verifyRegistrationCode(request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(response, "Verification successful", correlationId));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserDto>> register(
            @Valid @RequestBody RegisterRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        UserDto userDto = authService.register(request, ipAddress, userAgent);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(userDto, "Registration successful. Your account is verified and active.", correlationId));
    }

    @GetMapping("/verify-email")
    public ResponseEntity<ApiResponse<Void>> verifyEmail(
            @RequestParam("token") String token,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        authService.verifyEmail(token, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(null, "Email verified successfully. You can now log in.", correlationId));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        AuthResponse response = authService.login(request, ipAddress, userAgent);
        String message = response.isMfaRequired() ? "MFA verification required" : "Login successful";
        return ResponseEntity.ok(ApiResponse.success(response, message, correlationId));
    }

    @PostMapping("/mfa/verify")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyMfa(
            @Valid @RequestBody MfaVerifyRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        AuthResponse response = authService.verifyMfa(request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(response, "MFA verification successful", correlationId));
    }

    @PostMapping("/otp/request")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestOtp(
            @Valid @RequestBody OtpRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        Map<String, Object> response = authService.requestOtp(request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(response, "OTP sent successfully", correlationId));
    }

    @PostMapping("/otp/verify")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyOtp(
            @Valid @RequestBody OtpVerifyRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        AuthResponse response = authService.verifyOtp(request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(response, "OTP verified successfully", correlationId));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refreshToken(
            @Valid @RequestBody RefreshTokenRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        AuthResponse response = authService.refreshToken(request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(response, "Token refreshed successfully", correlationId));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestBody(required = false) RefreshTokenRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        String refreshToken = request != null ? request.getRefreshToken() : null;
        authService.logout(refreshToken, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(null, "Logged out successfully", correlationId));
    }

    @PostMapping("/logout-all")
    public ResponseEntity<ApiResponse<Void>> logoutAll(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(userIdHeader);
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        authService.logoutAll(userId, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(null, "Logged out from all devices successfully", correlationId));
    }

    @GetMapping("/sessions")
    public ResponseEntity<ApiResponse<List<SessionDto>>> getActiveSessions(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = "X-Refresh-Token", required = false) String currentRefreshToken,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
        List<SessionDto> sessions = authService.getActiveSessions(userId, currentRefreshToken);
        return ResponseEntity.ok(ApiResponse.success(sessions, "Active sessions retrieved successfully", correlationId));
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> revokeSession(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @PathVariable String sessionId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(userIdHeader);
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        authService.revokeSession(userId, sessionId, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(null, "Session revoked successfully", correlationId));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        authService.forgotPassword(request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(null, "If an account exists with that email, a password reset link has been sent.", correlationId));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        authService.resetPassword(request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(null, "Password reset successfully. Please log in with your new password.", correlationId));
    }

    @PostMapping("/mfa/setup")
    public ResponseEntity<ApiResponse<MfaSetupResponse>> setupMfa(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
        MfaSetupResponse response = authService.setupMfa(userId);
        return ResponseEntity.ok(ApiResponse.success(response, "MFA setup initiated. Scan QR code or enter secret in authenticator app.", correlationId));
    }

    @PostMapping("/mfa/confirm")
    public ResponseEntity<ApiResponse<List<String>>> confirmMfa(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @Valid @RequestBody MfaConfirmRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(userIdHeader);
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        List<String> backupCodes = authService.confirmMfa(userId, request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(backupCodes, "MFA successfully enabled. Save your backup recovery codes securely.", correlationId));
    }

    @PostMapping("/mfa/disable")
    public ResponseEntity<ApiResponse<Void>> disableMfa(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @Valid @RequestBody DisableMfaRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(userIdHeader);
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        authService.disableMfa(userId, request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(null, "MFA disabled successfully", correlationId));
    }

    @PostMapping("/bootstrap-admin")
    public ResponseEntity<ApiResponse<AuthResponse>> bootstrapAdmin(
            @Valid @RequestBody BootstrapAdminRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId,
            HttpServletRequest httpRequest) {
        String ipAddress = extractClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        AuthResponse response = authService.bootstrapFirstAdmin(request, ipAddress, userAgent);
        return ResponseEntity.ok(ApiResponse.success(response, "Root administrator bootstrapped successfully", correlationId));
    }

    private String resolveUserId(String headerUserId) {
        if (headerUserId != null && !headerUserId.isBlank()) {
            return headerUserId;
        }
        if (UserContext.isAuthenticated()) {
            return UserContext.getUserId();
        }
        throw new UnauthorizedException("User authentication required");
    }

    private String extractClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
