CREATE TABLE users (
    id                BIGSERIAL PRIMARY KEY,
    public_id         UUID         NOT NULL UNIQUE,
    email             CITEXT       NOT NULL UNIQUE,            -- EC42: case-insensitive
    password_hash     VARCHAR(100) NOT NULL,
    display_name      VARCHAR(50)  NOT NULL,
    avatar_key        VARCHAR(200),
    bio               VARCHAR(300),
    area_id           BIGINT       NOT NULL REFERENCES areas (id),
    phone             VARCHAR(20),                             -- private, never in public DTOs
    locale            VARCHAR(2)   NOT NULL DEFAULT 'bn' CHECK (locale IN ('bn', 'en')),
    role              VARCHAR(10)  NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'ADMIN')),
    status            VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    email_verified_at TIMESTAMPTZ,
    last_seen_at      TIMESTAMPTZ,
    signup_ip         VARCHAR(45),                             -- EC10: admin view of accounts sharing an IP
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX users_signup_ip ON users (signup_ip);

CREATE TABLE email_otps (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    code_hash  VARCHAR(64) NOT NULL,                           -- EC37: never stored in clear
    purpose    VARCHAR(10) NOT NULL CHECK (purpose IN ('VERIFY', 'RESET')),
    expires_at TIMESTAMPTZ NOT NULL,
    attempts   INT         NOT NULL DEFAULT 0,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX email_otps_user_purpose ON email_otps (user_id, purpose);

CREATE TABLE refresh_tokens (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id  UUID        NOT NULL,                           -- EC39: reuse revokes the family
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    user_agent VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX refresh_tokens_user ON refresh_tokens (user_id);
