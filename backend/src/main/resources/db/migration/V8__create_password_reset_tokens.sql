-- Password reset (#147). A reset link carries a random token; only its SHA-256 hash is stored, so a database
-- leak cannot be turned into working links. Tokens are single-use and short-lived.
CREATE TABLE password_reset_tokens (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    user_id     BIGINT      NOT NULL,
    token_hash  CHAR(64)    NOT NULL,
    expires_at  DATETIME(6) NOT NULL,
    used_at     DATETIME(6),
    created_at  DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_password_reset_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_password_reset_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_password_reset_tokens_user (user_id)
);

-- When the password last changed. Access tokens issued before it are rejected, so a reset signs out every
-- existing session. NULL for accounts that have never changed their password.
ALTER TABLE users ADD COLUMN password_changed_at DATETIME(6);
