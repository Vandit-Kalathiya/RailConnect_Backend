package com.railconnect.user_service.config;

import com.railconnect.common.event.auth.AuthEventType;
import com.railconnect.user_service.auth.event.AuthEventPublisher;
import com.railconnect.user_service.entity.Role;
import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.entity.UserPreference;
import com.railconnect.user_service.entity.UserStatus;
import com.railconnect.user_service.repository.RoleRepository;
import com.railconnect.user_service.repository.UserPreferenceRepository;
import com.railconnect.user_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Startup runner that verifies at least one administrator exists in the system.
 * If zero active administrators exist, it auto-provisions or elevates the default root admin account.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrapRunner implements ApplicationRunner {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthEventPublisher authEventPublisher;

    @Value("${railconnect.bootstrap.initial-admin-email:${INITIAL_ADMIN_EMAIL:}}")
    private String initialAdminEmail;

    @Value("${railconnect.bootstrap.initial-admin-password:${INITIAL_ADMIN_PASSWORD:}}")
    private String initialAdminPassword;

    @Value("${railconnect.bootstrap.initial-admin-name:${INITIAL_ADMIN_NAME:}}")
    private String initialAdminName;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        long activeAdmins = userRepository.countActiveAdmins();
        if (activeAdmins > 0) {
            log.info(">> [BOOTSTRAP CHECK] {} active administrator account(s) detected. Root admin provisioning skipped.", activeAdmins);
            return;
        }

        if (initialAdminEmail == null || initialAdminEmail.isBlank() ||
            initialAdminPassword == null || initialAdminPassword.isBlank()) {
            log.warn(">> [BOOTSTRAP SKIPPED] Zero active administrators detected, but INITIAL_ADMIN_EMAIL / INITIAL_ADMIN_PASSWORD are not configured in .env. Skipping automated provisioning.");
            return;
        }

        log.warn(">> [BOOTSTRAP WARNING] ZERO active administrators detected in system! Auto-provisioning default root administrator...");

        Role adminRole = roleRepository.findByName("ROLE_ADMIN")
                .orElseGet(() -> roleRepository.save(new Role(UUID.randomUUID().toString(), "ROLE_ADMIN", "Superuser administrator", 4, true)));

        Role userRole = roleRepository.findByName("ROLE_USER")
                .orElseGet(() -> roleRepository.save(new Role(UUID.randomUUID().toString(), "ROLE_USER", "Standard passenger user", 0, true)));

        Optional<User> existingUserOpt = userRepository.findByEmail(initialAdminEmail);
        User adminUser;

        if (existingUserOpt.isPresent()) {
            adminUser = existingUserOpt.get();
            adminUser.addRole(adminRole);
            adminUser.setStatus(UserStatus.ACTIVE);
            adminUser.setEmailVerified(true);
            adminUser.setUpdatedAt(Instant.now());
            log.info(">> [BOOTSTRAP] Existing user '{}' elevated to ROLE_ADMIN.", adminUser.getEmail());
        } else {
            adminUser = new User(UUID.randomUUID().toString(), initialAdminEmail, initialAdminName, "+919999999999");
            adminUser.setPasswordHash(passwordEncoder.encode(initialAdminPassword));
            adminUser.setStatus(UserStatus.ACTIVE);
            adminUser.setEmailVerified(true);
            adminUser.setPhoneVerified(true);
            adminUser.addRole(userRole);
            adminUser.addRole(adminRole);

            User saved = userRepository.save(adminUser);
            userPreferenceRepository.save(new UserPreference(UUID.randomUUID().toString(), saved));
            adminUser = saved;
            log.info(">> [BOOTSTRAP] New Root Administrator account created with email: '{}'", adminUser.getEmail());
        }

        userRepository.save(adminUser);

        authEventPublisher.publishEvent(
                AuthEventType.ADMIN_BOOTSTRAPPED,
                adminUser.getId(),
                adminUser.getEmail(),
                adminUser.getPhoneNumber(),
                "127.0.0.1",
                "SystemBootstrapRunner",
                Map.of("action", "STARTUP_ADMIN_BOOTSTRAP", "adminEmail", initialAdminEmail)
        );

        log.info(">> [BOOTSTRAP SUCCESS] Root Administrator is ready. Active admin count: {}", userRepository.countActiveAdmins());
    }
}
