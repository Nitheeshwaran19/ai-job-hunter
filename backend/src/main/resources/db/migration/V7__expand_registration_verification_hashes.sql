ALTER TABLE pending_account_registrations
    ALTER COLUMN otp_hash TYPE VARCHAR(100),
    ALTER COLUMN verification_token_hash TYPE VARCHAR(100);
