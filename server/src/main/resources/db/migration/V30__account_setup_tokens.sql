-- One-time account setup links for auto-onboarded FSSAI owners.
-- The raw token is never stored: only its SHA-256 hex hash. A user may have
-- more than one active token (email link + tracker link); all of them are
-- consumed when setup completes.
ALTER TABLE users ADD COLUMN IF NOT EXISTS setup_completed_at TIMESTAMP;

CREATE TABLE IF NOT EXISTS account_setup_tokens (
    id              BIGSERIAL PRIMARY KEY,
    token_hash      VARCHAR(64) NOT NULL,
    user_id         BIGINT      NOT NULL,
    license_number  VARCHAR(32),
    expires_at      TIMESTAMP   NOT NULL,
    consumed_at     TIMESTAMP,
    created_at      TIMESTAMP   NOT NULL,
    CONSTRAINT uq_account_setup_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX IF NOT EXISTS idx_account_setup_tokens_user
    ON account_setup_tokens (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_account_setup_tokens_hash
    ON account_setup_tokens (token_hash);
