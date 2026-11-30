package com.clausify.user.reset;

import com.clausify.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.Instant;

/**
 * One emailed reset link (V8). The raw token is never stored, only its SHA-256 hash. A used link is deleted, so the
 * table's {@code used_at} column stays unused; {@code created_at} is filled by the database for auditing.
 */
@Entity
@Table(name = "password_reset_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class PasswordResetToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User user;

    @Column(name = "token_hash", nullable = false, length = 64)
    @ToString.Exclude
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;



    /** Usable until it expires; using it deletes it. */
    public boolean isUsable(Instant now) {
        return now.isBefore(expiresAt);
    }
}
