package com.railconnect.user_service.repository;

import com.railconnect.user_service.entity.User;
import com.railconnect.user_service.entity.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    Optional<User> findByPhoneNumber(String phoneNumber);
    boolean existsByPhoneNumber(String phoneNumber);

    @Query("SELECT COUNT(u) FROM User u JOIN u.roles r WHERE r.name = 'ROLE_ADMIN' AND u.status = :status")
    long countActiveAdmins(@Param("status") UserStatus status);

    default long countActiveAdmins() {
        return countActiveAdmins(UserStatus.ACTIVE);
    }

    @Query("SELECT COUNT(u) FROM User u JOIN u.roles r WHERE r.name = :roleName AND u.status = :status")
    long countActiveUsersWithRole(@Param("roleName") String roleName, @Param("status") UserStatus status);

    default long countActiveUsersWithRole(String roleName) {
        return countActiveUsersWithRole(roleName, UserStatus.ACTIVE);
    }
}
