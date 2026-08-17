package com.railconnect.user_service.repository;

import com.railconnect.user_service.entity.MfaBackupCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MfaBackupCodeRepository extends JpaRepository<MfaBackupCode, String> {

    @Query("SELECT c FROM MfaBackupCode c WHERE c.user.id = :userId AND c.usedAt IS NULL")
    List<MfaBackupCode> findUnusedByUserId(@Param("userId") String userId);

    @Query("SELECT c FROM MfaBackupCode c WHERE c.user.id = :userId AND c.codeHash = :codeHash AND c.usedAt IS NULL")
    Optional<MfaBackupCode> findUnusedByUserIdAndHash(@Param("userId") String userId, @Param("codeHash") String codeHash);

    @Modifying
    @Query("DELETE FROM MfaBackupCode c WHERE c.user.id = :userId")
    int deleteAllByUserId(@Param("userId") String userId);
}
