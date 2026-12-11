package com.railconnect.user_service.auth;

import com.railconnect.common.event.auth.AuthEventType;
import com.railconnect.common.exception.DuplicateResourceException;
import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.common.exception.UnauthorizedException;
import com.railconnect.common.exception.ValidationException;
import com.railconnect.user_service.auth.dto.AuthResponse;
import com.railconnect.user_service.auth.dto.LoginRequest;
import com.railconnect.user_service.auth.dto.RefreshTokenRequest;
import com.railconnect.user_service.auth.dto.RegisterRequest;
import com.railconnect.user_service.auth.event.AuthEventPublisher;
import com.railconnect.user_service.auth.service.AuthServiceImpl;
import com.railconnect.user_service.dto.UserDto;
import com.railconnect.user_service.entity.EmailVerificationToken;
import com.railconnect.user_service.entity.RefreshToken;
import com.railconnect.user_service.entity.Role;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.entity.UserStatus;
import com.railconnect.user_service.repository.EmailVerificationTokenRepository;
import com.railconnect.user_service.repository.MfaBackupCodeRepository;
import com.railconnect.user_service.repository.PasswordResetTokenRepository;
import com.railconnect.user_service.repository.RefreshTokenRepository;
import com.railconnect.user_service.repository.RoleRepository;
import com.railconnect.user_service.repository.UserPreferenceRepository;
import com.railconnect.user_service.repository.UserRepository;
import com.railconnect.user_service.security.AccountLockoutService;
import com.railconnect.user_service.security.AesGcmEncryptor;
import com.railconnect.user_service.security.JwtTokenProvider;
import com.railconnect.user_service.security.PasswordPolicyValidator;
import com.railconnect.user_service.security.TotpService;
import org.apache.commons.codec.digest.DigestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock
    private EmailVerificationTokenRepository emailVerificationTokenRepository;
    @Mock
    private MfaBackupCodeRepository mfaBackupCodeRepository;
    @Mock
    private UserPreferenceRepository userPreferenceRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PasswordPolicyValidator passwordPolicyValidator;
    @Mock
    private AccountLockoutService accountLockoutService;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private AesGcmEncryptor aesGcmEncryptor;
    @Mock
    private TotpService totpService;
    @Mock
    private AuthEventPublisher authEventPublisher;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private AuthServiceImpl authService;

    private User sampleUser;
    private Role sampleRole;

    @BeforeEach
    void setUp() {
        sampleUser = new User("user-123", "alice@railconnect.com", "Alice Smith", "1234567890");
        sampleUser.setPasswordHash("hashed_password");
        sampleUser.setEmailVerified(true);
        sampleUser.setPhoneVerified(true);
        sampleUser.setStatus(UserStatus.ACTIVE);
        sampleRole = new Role("role-1", "ROLE_USER");
        sampleUser.addRole(sampleRole);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void testRegisterSuccess() {
        RegisterRequest request = new RegisterRequest("alice@railconnect.com", "Password#12345", "Alice Smith", "1234567890");

        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.getPhoneNumber())).thenReturn(false);
        when(valueOperations.get("reg:verified:email:alice@railconnect.com")).thenReturn("VERIFIED");
        when(valueOperations.get("reg:verified:phone:1234567890")).thenReturn("VERIFIED");
        when(passwordEncoder.encode(request.getPassword())).thenReturn("encoded_pass");
        when(roleRepository.findByName("ROLE_USER")).thenReturn(Optional.of(sampleRole));
        when(userRepository.save(any(User.class))).thenReturn(sampleUser);

        UserDto userDto = authService.register(request, "127.0.0.1", "JUnit");

        assertNotNull(userDto);
        assertEquals("alice@railconnect.com", userDto.getEmail());
        verify(emailVerificationTokenRepository, never()).save(any());
        verify(redisTemplate, times(1)).delete("reg:verified:email:alice@railconnect.com");
        verify(redisTemplate, times(1)).delete("reg:verified:phone:1234567890");
        verify(authEventPublisher, times(1)).publishEvent(eq(com.railconnect.common.event.auth.AuthEventType.USER_REGISTERED), any(), any(), any(), any(), any(), any());
    }

    @Test
    void testRegisterWithoutVerifiedEmailThrows() {
        RegisterRequest request = new RegisterRequest("alice@railconnect.com", "Password#12345", "Alice Smith", "1234567890");
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.getPhoneNumber())).thenReturn(false);
        when(valueOperations.get("reg:verified:email:alice@railconnect.com")).thenReturn(null);

        assertThrows(ValidationException.class, () -> authService.register(request, "127.0.0.1", "JUnit"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testRegisterWithoutVerifiedPhoneThrows() {
        RegisterRequest request = new RegisterRequest("alice@railconnect.com", "Password#12345", "Alice Smith", "+919876543210");
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.getPhoneNumber())).thenReturn(false);
        when(valueOperations.get("reg:verified:email:alice@railconnect.com")).thenReturn("VERIFIED");
        when(valueOperations.get("reg:verified:phone:+919876543210")).thenReturn(null);

        assertThrows(ValidationException.class, () -> authService.register(request, "127.0.0.1", "JUnit"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testSendAndVerifyRegistrationCodeForEmailAndPhone() {
        var emailReq = com.railconnect.user_service.auth.dto.OtpRequest.builder().email("new@railconnect.com").build();
        when(userRepository.existsByEmail("new@railconnect.com")).thenReturn(false);

        var sendEmailRes = authService.sendRegistrationCode(emailReq, "127.0.0.1", "JUnit");
        assertEquals("EMAIL", sendEmailRes.get("channel"));
        assertNull(sendEmailRes.get("demoCode"));

        var emailVerifyReq = new com.railconnect.user_service.auth.dto.OtpVerifyRequest();
        emailVerifyReq.setEmail("new@railconnect.com");
        emailVerifyReq.setOtp("654321");
        when(valueOperations.get("reg:code:email:new@railconnect.com")).thenReturn(DigestUtils.sha256Hex("654321") + ":0");

        var verifyEmailRes = authService.verifyRegistrationCode(emailVerifyReq, "127.0.0.1", "JUnit");
        assertEquals(true, verifyEmailRes.get("verified"));
        verify(valueOperations, times(1)).set(eq("reg:verified:email:new@railconnect.com"), eq("VERIFIED"), anyLong(), any());

        var phoneReq = com.railconnect.user_service.auth.dto.OtpRequest.builder().phoneNumber("+919876543210").build();
        when(userRepository.existsByPhoneNumber("+919876543210")).thenReturn(false);

        var sendPhoneRes = authService.sendRegistrationCode(phoneReq, "127.0.0.1", "JUnit");
        assertEquals("SMS", sendPhoneRes.get("channel"));

        var phoneVerifyReq = new com.railconnect.user_service.auth.dto.OtpVerifyRequest();
        phoneVerifyReq.setPhoneNumber("+919876543210");
        phoneVerifyReq.setOtp("112233");
        when(valueOperations.get("reg:code:phone:+919876543210")).thenReturn(DigestUtils.sha256Hex("112233") + ":0");

        var verifyPhoneRes = authService.verifyRegistrationCode(phoneVerifyReq, "127.0.0.1", "JUnit");
        assertEquals(true, verifyPhoneRes.get("verified"));
        verify(valueOperations, times(1)).set(eq("reg:verified:phone:+919876543210"), eq("VERIFIED"), anyLong(), any());
    }

    @Test
    void testLoginUnverifiedUserThrowsUnauthorized() {
        sampleUser.setEmailVerified(false);
        sampleUser.setStatus(UserStatus.PENDING_VERIFICATION);
        LoginRequest request = new LoginRequest("alice@railconnect.com", "Password#12345");

        when(userRepository.findByEmail("alice@railconnect.com")).thenReturn(Optional.of(sampleUser));
        when(accountLockoutService.isLocked(sampleUser)).thenReturn(false);

        assertThrows(UnauthorizedException.class, () -> authService.login(request, "127.0.0.1", "JUnit"));
    }

    // ------------------------------------------------------------------ OTP request

    @Test
    void testRequestOtpForEmailPublishesEmailChannel() {
        var request = com.railconnect.user_service.auth.dto.OtpRequest.builder()
                .email("alice@railconnect.com")
                .build();

        var response = authService.requestOtp(request, "127.0.0.1", "JUnit");

        assertEquals("EMAIL", response.get("channel"));
        verify(authEventPublisher, times(1)).publishEvent(
                eq(com.railconnect.common.event.auth.AuthEventType.OTP_REQUESTED),
                isNull(),
                eq("alice@railconnect.com"),
                isNull(),
                eq("127.0.0.1"),
                eq("JUnit"),
                any());
    }

    @Test
    void testRequestOtpForPhonePublishesSmsChannel() {
        var request = com.railconnect.user_service.auth.dto.OtpRequest.builder()
                .phoneNumber("+919876543210")
                .build();

        var response = authService.requestOtp(request, "127.0.0.1", "JUnit");

        assertEquals("SMS", response.get("channel"));
        verify(authEventPublisher, times(1)).publishEvent(
                eq(com.railconnect.common.event.auth.AuthEventType.OTP_REQUESTED),
                isNull(),
                isNull(),
                eq("+919876543210"),
                eq("127.0.0.1"),
                eq("JUnit"),
                any());
    }

    /**
     * The OTP request path is pre-authentication and accepts arbitrary input. If the published
     * event carried a real user id for known accounts and null for unknown ones, any consumer of
     * {@code auth.events} could distinguish registered addresses from unregistered ones, turning an
     * internal topic into a user-enumeration oracle. Attribution must therefore stay uniform.
     */
    @Test
    void testRequestOtpNeverRevealsWhetherTheAccountExists() {
        var known = authService.requestOtp(
                com.railconnect.user_service.auth.dto.OtpRequest.builder().email("alice@railconnect.com").build(),
                "127.0.0.1", "JUnit");

        var unknown = authService.requestOtp(
                com.railconnect.user_service.auth.dto.OtpRequest.builder().email("nobody@railconnect.com").build(),
                "127.0.0.1", "JUnit");

        // Identical outward shape for a registered and an unregistered address.
        assertEquals(known.get("channel"), unknown.get("channel"));
        assertEquals(known.get("expiresIn"), unknown.get("expiresIn"));

        // The strongest form of the guarantee: the user store is never consulted at all on this
        // path, so there is no account-existence signal to leak in the first place.
        verify(userRepository, never()).findByEmail(any());
        verify(userRepository, never()).findByPhoneNumber(any());

        verify(authEventPublisher, times(2)).publishEvent(
                eq(com.railconnect.common.event.auth.AuthEventType.OTP_REQUESTED),
                isNull(),
                any(),
                any(),
                any(),
                any(),
                any());
    }

    @Test
    void testRequestOtpWithNoTargetIsRejected() {
        var request = com.railconnect.user_service.auth.dto.OtpRequest.builder().build();

        assertThrows(com.railconnect.common.exception.ValidationException.class,
                () -> authService.requestOtp(request, "127.0.0.1", "JUnit"));

        verify(authEventPublisher, never()).publishEvent(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void testRegisterDuplicateEmailThrows() {
        RegisterRequest request = new RegisterRequest("alice@railconnect.com", "Password#12345", "Alice Smith", "1234567890");
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () -> authService.register(request, "127.0.0.1", "JUnit"));
    }

    @Test
    void testLoginSuccess() {
        LoginRequest request = new LoginRequest("alice@railconnect.com", "Password#12345");

        when(userRepository.findByEmail("alice@railconnect.com")).thenReturn(Optional.of(sampleUser));
        when(accountLockoutService.isLocked(sampleUser)).thenReturn(false);
        when(passwordEncoder.matches("Password#12345", "hashed_password")).thenReturn(true);
        when(jwtTokenProvider.generateAccessToken(any(), any(), any(), anyBoolean(), anyBoolean(), anyBoolean())).thenReturn("mock.jwt.token");
        when(jwtTokenProvider.getAccessTokenTtlMs()).thenReturn(900000L);

        AuthResponse response = authService.login(request, "127.0.0.1", "JUnit");

        assertNotNull(response);
        assertEquals("mock.jwt.token", response.getAccessToken());
        assertNotNull(response.getRefreshToken());
        assertFalse(response.isMfaRequired());
        verify(accountLockoutService, times(1)).resetFailedAttempts(sampleUser);
        verify(refreshTokenRepository, times(1)).save(any());
    }

    @Test
    void testLoginUserNotFoundThrowsResourceNotFound() {
        LoginRequest request = new LoginRequest("missing@railconnect.com", "Password#12345");

        when(userRepository.findByEmail("missing@railconnect.com")).thenReturn(Optional.empty());
        when(userRepository.findByPhoneNumber("missing@railconnect.com")).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> authService.login(request, "127.0.0.1", "JUnit")
        );
        assertTrue(ex.getMessage().toLowerCase().contains("register"));
        verify(authEventPublisher, times(1)).publishEvent(
                eq(AuthEventType.LOGIN_FAILED),
                isNull(),
                eq("missing@railconnect.com"),
                isNull(),
                eq("127.0.0.1"),
                eq("JUnit"),
                anyMap()
        );
    }

    @Test
    void testLoginBadPasswordThrows() {
        LoginRequest request = new LoginRequest("alice@railconnect.com", "WrongPassword#123");

        when(userRepository.findByEmail("alice@railconnect.com")).thenReturn(Optional.of(sampleUser));
        when(accountLockoutService.isLocked(sampleUser)).thenReturn(false);
        when(passwordEncoder.matches("WrongPassword#123", "hashed_password")).thenReturn(false);

        assertThrows(UnauthorizedException.class, () -> authService.login(request, "127.0.0.1", "JUnit"));
        verify(accountLockoutService, times(1)).recordFailedAttempt(sampleUser);
    }

    @Test
    void testRefreshTokenRotationSuccess() {
        String rawToken = "raw-refresh-token-12345";
        String tokenHash = DigestUtils.sha256Hex(rawToken);

        RefreshToken storedToken = new RefreshToken(
                sampleUser,
                tokenHash,
                "Mozilla",
                "127.0.0.1",
                Instant.now().plus(7, ChronoUnit.DAYS)
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(storedToken));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(i -> i.getArgument(0));
        when(jwtTokenProvider.generateAccessToken(any(), any(), any(), anyBoolean(), anyBoolean(), anyBoolean())).thenReturn("new.access.token");

        RefreshTokenRequest request = new RefreshTokenRequest(rawToken);
        AuthResponse response = authService.refreshToken(request, "127.0.0.1", "Mozilla");

        assertNotNull(response);
        assertEquals("new.access.token", response.getAccessToken());
        assertNotNull(response.getRefreshToken());
        assertNotEquals(rawToken, response.getRefreshToken());
        assertTrue(storedToken.isRevoked());
    }

    @Test
    void testRefreshTokenSuspiciousReuseRevokesTokenFamily() {
        String rawToken = "reused-revoked-token";
        String tokenHash = DigestUtils.sha256Hex(rawToken);

        RefreshToken revokedToken = new RefreshToken(
                sampleUser,
                tokenHash,
                "Mozilla",
                "127.0.0.1",
                Instant.now().plus(7, ChronoUnit.DAYS)
        );
        revokedToken.setRevokedAt(Instant.now().minus(1, ChronoUnit.HOURS)); // already revoked!

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(revokedToken));

        RefreshTokenRequest request = new RefreshTokenRequest(rawToken);

        assertThrows(UnauthorizedException.class, () -> authService.refreshToken(request, "127.0.0.1", "Mozilla"));
        verify(refreshTokenRepository, times(1)).revokeAllForUser(eq("user-123"), any());
        verify(authEventPublisher, times(1)).publishEvent(eq(com.railconnect.common.event.auth.AuthEventType.SUSPICIOUS_TOKEN_REUSE), any(), any(), any(), any(), any(), any());
    }

    @Test
    void testSetupMfaGeneratesSecretAndQr() {
        when(userRepository.findById("user-123")).thenReturn(Optional.of(sampleUser));
        when(totpService.generateSecret()).thenReturn("JBSWY3DPEHPK3PXP");
        when(aesGcmEncryptor.encrypt("JBSWY3DPEHPK3PXP")).thenReturn("encrypted_secret");
        when(totpService.getOtpAuthUrl(eq("JBSWY3DPEHPK3PXP"), eq(sampleUser.getEmail())))
                .thenReturn("otpauth://totp/RailConnect:alice@railconnect.com?secret=JBSWY3DPEHPK3PXP&issuer=RailConnect");
        when(totpService.generateQrCodeDataUrl(any(), eq(300), eq(300)))
                .thenReturn("data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==");

        var response = authService.setupMfa("user-123");

        assertNotNull(response);
        assertEquals("JBSWY3DPEHPK3PXP", response.getSecret());
        assertEquals("JBSWY3DPEHPK3PXP", response.getSecretKey());
        assertNotNull(response.getQrCode());
        verify(userRepository, times(1)).save(sampleUser);
    }

    @Test
    void testConfirmMfaSuccess() {
        sampleUser.setMfaSecretEncrypted("encrypted_secret");
        when(userRepository.findById("user-123")).thenReturn(Optional.of(sampleUser));
        when(aesGcmEncryptor.decrypt("encrypted_secret")).thenReturn("JBSWY3DPEHPK3PXP");
        when(totpService.verifyCode("JBSWY3DPEHPK3PXP", "123456")).thenReturn(true);

        var request = new com.railconnect.user_service.auth.dto.MfaConfirmRequest("123456");
        var backupCodes = authService.confirmMfa("user-123", request, "127.0.0.1", "Mozilla");

        assertNotNull(backupCodes);
        assertEquals(8, backupCodes.size());
        assertTrue(sampleUser.isMfaEnabled());
        verify(mfaBackupCodeRepository, times(8)).save(any());
        verify(authEventPublisher, times(1)).publishEvent(eq(com.railconnect.common.event.auth.AuthEventType.MFA_ENABLED), any(), any(), any(), any(), any(), any());
    }

    @Test
    void testVerifyEmailSuccess() {
        String rawToken = "valid-email-token";
        String tokenHash = DigestUtils.sha256Hex(rawToken);
        sampleUser.setEmailVerified(false);
        sampleUser.setStatus(UserStatus.PENDING_VERIFICATION);

        EmailVerificationToken token = new EmailVerificationToken(
                sampleUser,
                tokenHash,
                Instant.now().plus(24, ChronoUnit.HOURS)
        );

        when(emailVerificationTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(token));

        authService.verifyEmail(rawToken, "127.0.0.1", "JUnit");

        assertTrue(sampleUser.isEmailVerified());
        assertEquals(UserStatus.ACTIVE, sampleUser.getStatus());
        assertNotNull(token.getUsedAt());
        verify(emailVerificationTokenRepository, times(1)).save(token);
        verify(userRepository, times(1)).save(sampleUser);
        verify(authEventPublisher, times(1)).publishEvent(
                eq(AuthEventType.USER_EMAIL_VERIFIED),
                eq(sampleUser.getId()),
                eq(sampleUser.getEmail()),
                eq(sampleUser.getPhoneNumber()),
                eq("127.0.0.1"),
                eq("JUnit"),
                anyMap()
        );
    }

    @Test
    void testVerifyEmailAlreadyVerifiedWithUsedTokenIsIdempotent() {
        String rawToken = "already-used-token";
        String tokenHash = DigestUtils.sha256Hex(rawToken);
        sampleUser.setEmailVerified(true);
        sampleUser.setStatus(UserStatus.ACTIVE);

        EmailVerificationToken token = new EmailVerificationToken(
                sampleUser,
                tokenHash,
                Instant.now().plus(24, ChronoUnit.HOURS)
        );
        token.setUsedAt(Instant.now().minus(5, ChronoUnit.SECONDS));

        when(emailVerificationTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(token));

        assertDoesNotThrow(() -> authService.verifyEmail(rawToken, "127.0.0.1", "JUnit"));
        verify(emailVerificationTokenRepository, never()).save(any());
        verify(userRepository, never()).save(any());
        verify(authEventPublisher, never()).publishEvent(eq(AuthEventType.USER_EMAIL_VERIFIED), any(), any(), any(), any(), any(), any());
    }

    @Test
    void testVerifyEmailExpiredTokenThrowsValidationException() {
        String rawToken = "expired-email-token";
        String tokenHash = DigestUtils.sha256Hex(rawToken);
        sampleUser.setEmailVerified(false);

        EmailVerificationToken token = new EmailVerificationToken(
                sampleUser,
                tokenHash,
                Instant.now().minus(1, ChronoUnit.MINUTES)
        );

        when(emailVerificationTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(token));

        ValidationException ex = assertThrows(
                ValidationException.class,
                () -> authService.verifyEmail(rawToken, "127.0.0.1", "JUnit")
        );
        assertTrue(ex.getMessage().toLowerCase().contains("expired"));
    }
}
