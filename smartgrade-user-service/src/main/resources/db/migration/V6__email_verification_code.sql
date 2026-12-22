CREATE TABLE email_verification_code (
    code_id VARCHAR(64) PRIMARY KEY,
    email VARCHAR(254) NOT NULL,
    purpose VARCHAR(32) NOT NULL,
    target_account VARCHAR(64) NOT NULL,
    teacher_id BIGINT,
    code_salt VARCHAR(128) NOT NULL,
    code_hash VARCHAR(128) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    attempts INT NOT NULL,
    used BOOLEAN NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_email_code_lookup
    ON email_verification_code(email, purpose, target_account, used, created_at);
