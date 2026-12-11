package com.railconnect.user_service.auth.service;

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
import com.railconnect.user_service.auth.dto.BootstrapAdminRequest;
import com.railconnect.user_service.dto.UserDto;

import java.util.List;
import java.util.Map;

public interface AuthService {

    Map<String, Object> sendRegistrationCode(OtpRequest request, String ipAddress, String userAgent);

    Map<String, Object> verifyRegistrationCode(OtpVerifyRequest request, String ipAddress, String userAgent);

    UserDto register(RegisterRequest request, String ipAddress, String userAgent);

    void verifyEmail(String token, String ipAddress, String userAgent);

    AuthResponse login(LoginRequest request, String ipAddress, String userAgent);

    AuthResponse verifyMfa(MfaVerifyRequest request, String ipAddress, String userAgent);

    Map<String, Object> requestOtp(OtpRequest request, String ipAddress, String userAgent);

    AuthResponse verifyOtp(OtpVerifyRequest request, String ipAddress, String userAgent);

    AuthResponse refreshToken(RefreshTokenRequest request, String ipAddress, String userAgent);

    void logout(String refreshToken, String ipAddress, String userAgent);

    void logoutAll(String userId, String ipAddress, String userAgent);

    List<SessionDto> getActiveSessions(String userId, String currentRefreshToken);

    void revokeSession(String userId, String sessionId, String ipAddress, String userAgent);

    void forgotPassword(ForgotPasswordRequest request, String ipAddress, String userAgent);

    void resetPassword(ResetPasswordRequest request, String ipAddress, String userAgent);

    MfaSetupResponse setupMfa(String userId);

    List<String> confirmMfa(String userId, MfaConfirmRequest request, String ipAddress, String userAgent);

    void disableMfa(String userId, DisableMfaRequest request, String ipAddress, String userAgent);

    AuthResponse bootstrapFirstAdmin(BootstrapAdminRequest request, String ipAddress, String userAgent);
}
