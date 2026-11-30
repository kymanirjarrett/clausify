package com.clausify.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Emails are stored lowercased (see AuthService), so callers pass a normalized email. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Only the one column the token check needs on every request, not the whole user. */
    @Query("select u.passwordChangedAt from User u where u.id = :id")
    Optional<Instant> findPasswordChangedAtById(Long id);
}
