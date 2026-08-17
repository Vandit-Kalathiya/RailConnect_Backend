package com.railconnect.user_service.security;

import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.entity.UserStatus;
import com.railconnect.user_service.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
public class AccountLockoutService {

    private static final Logger log = LoggerFactory.getLogger(AccountLockoutService.class);

    private static final int THRESHOLD_TIER_1 = 5;
    private static final Duration LOCKOUT_TIER_1 = Duration.ofMinutes(5);

    private static final int THRESHOLD_TIER_2 = 10;
    private static final Duration LOCKOUT_TIER_2 = Duration.ofMinutes(30);

    private static final int THRESHOLD_TIER_3 = 15;
    private static final Duration LOCKOUT_TIER_3 = Duration.ofHours(2);

    private final UserRepository userRepository;

    public AccountLockoutService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public boolean isLocked(User user) {
        if (user.getStatus() == UserStatus.DISABLED) {
            return true;
        }
        if (user.getStatus() == UserStatus.LOCKED) {
            if (user.getLockedUntil() != null && Instant.now().isAfter(user.getLockedUntil())) {
                // Lock has expired - auto-unlock on check
                user.setStatus(UserStatus.ACTIVE);
                user.setLockedUntil(null);
                user.setFailedLoginAttempts(0);
                userRepository.save(user);
                return false;
            }
            return true;
        }
        return false;
    }

    @Transactional
    public void recordFailedAttempt(User user) {
        int attempts = user.getFailedLoginAttempts() + 1;
        user.setFailedLoginAttempts(attempts);

        Instant now = Instant.now();
        if (attempts >= THRESHOLD_TIER_3) {
            user.setStatus(UserStatus.LOCKED);
            user.setLockedUntil(now.plus(LOCKOUT_TIER_3));
            log.warn("Account locked for userId={} (Tier 3: 2 hours) due to {} failed attempts", user.getId(), attempts);
        } else if (attempts >= THRESHOLD_TIER_2) {
            user.setStatus(UserStatus.LOCKED);
            user.setLockedUntil(now.plus(LOCKOUT_TIER_2));
            log.warn("Account locked for userId={} (Tier 2: 30 minutes) due to {} failed attempts", user.getId(), attempts);
        } else if (attempts >= THRESHOLD_TIER_1) {
            user.setStatus(UserStatus.LOCKED);
            user.setLockedUntil(now.plus(LOCKOUT_TIER_1));
            log.warn("Account locked for userId={} (Tier 1: 5 minutes) due to {} failed attempts", user.getId(), attempts);
        }

        userRepository.save(user);
    }

    @Transactional
    public void resetFailedAttempts(User user) {
        if (user.getFailedLoginAttempts() > 0 || user.getLockedUntil() != null) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            if (user.getStatus() == UserStatus.LOCKED) {
                user.setStatus(UserStatus.ACTIVE);
            }
            userRepository.save(user);
        }
    }
}
