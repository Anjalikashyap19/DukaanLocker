ALTER TABLE account_setup_tokens ADD COLUMN IF NOT EXISTS verified_mobile VARCHAR(15);
ALTER TABLE account_setup_tokens ADD COLUMN IF NOT EXISTS otp_verified_at TIMESTAMP;
