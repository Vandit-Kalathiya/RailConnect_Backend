package com.railconnect.user_service.auth.scheduler;

import com.railconnect.user_service.repository.EmailVerificationTokenRepository;
import com.railconnect.user_service.repository.PasswordResetTokenRepository;
import com.railconnect.user_service.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Component
public class TokenCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(TokenCleanupScheduler.class);
    private static final Duration RETENTION_WINDOW = Duration.ofDays(30);

    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;

    public TokenCleanupScheduler(RefreshTokenRepository refreshTokenRepository,
                                 PasswordResetTokenRepository passwordResetTokenRepository,
                                 EmailVerificationTokenRepository emailVerificationTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
    }

    @Scheduled(cron = "0 0 * * * *") // Run at the top of every hour
    @Transactional
    public void cleanupExpiredTokens() {
        Instant cutoff = Instant.now().minus(RETENTION_WINDOW);
        try {
            int deletedRefresh = refreshTokenRepository.deleteByExpiresAtBefore(cutoff);
            int deletedReset = passwordResetTokenRepository.deleteExpiredOrUsedBefore(Instant.now());
            int deletedVerification = emailVerificationTokenRepository.deleteExpiredOrUsedBefore(Instant.now());

            if (deletedRefresh > 0 || deletedReset > 0 || deletedVerification > 0) {
                log.info("Token cleanup completed: purged {} refresh tokens, {} reset tokens, {} verification tokens",
                        deletedRefresh, deletedReset, deletedVerification);
            }
        } catch (Exception ex) {
            log.error("Failed to run scheduled token cleanup", ex);
        }
    }
}
