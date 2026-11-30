package com.clausify.user.reset;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    /** Uses one unexpired link: 1 if this call claimed it, 0 if it was already used, expired, or never existed. */
    @Modifying(flushAutomatically = true)
    @Query("delete from PasswordResetToken t where t.tokenHash = :tokenHash and t.expiresAt > :now")
    int claim(String tokenHash, Instant now);

    /** Revokes every link for the user once a reset succeeds. Flushes the new password first. */
    @Modifying(flushAutomatically = true)
    @Query("delete from PasswordResetToken t where t.user.id = :userId")
    void deleteAllByUserId(Long userId);

    /** Housekeeping when a new link is issued; unexpired links stay valid. */
    @Modifying(flushAutomatically = true)
    @Query("delete from PasswordResetToken t where t.user.id = :userId and t.expiresAt <= :now")
    void deleteExpiredByUserId(Long userId, Instant now);
}
