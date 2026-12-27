CREATE TABLE conversations (
    id              BIGSERIAL PRIMARY KEY,
    public_id       UUID        NOT NULL UNIQUE,
    listing_id      BIGINT      NOT NULL REFERENCES listings (id),
    user_a_id       BIGINT      NOT NULL REFERENCES users (id),
    user_b_id       BIGINT      NOT NULL REFERENCES users (id),
    last_message_at TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (user_a_id < user_b_id),                      -- one row per pair, whoever starts it
    UNIQUE (listing_id, user_a_id, user_b_id)
);
CREATE INDEX conversations_user_a ON conversations (user_a_id, last_message_at DESC);
CREATE INDEX conversations_user_b ON conversations (user_b_id, last_message_at DESC);

CREATE TABLE messages (
    id              BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT      NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    sender_id       BIGINT REFERENCES users (id),       -- NULL = system message
    kind            VARCHAR(10) NOT NULL CHECK (kind IN ('TEXT', 'IMAGE', 'SYSTEM')),
    body            VARCHAR(2000),                      -- EC25
    image_key       VARCHAR(200),
    client_id       VARCHAR(64),                        -- EC23: resend de-duplication
    system_code     VARCHAR(40),
    system_payload  JSONB,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((kind = 'SYSTEM') = (sender_id IS NULL))
);
CREATE INDEX messages_conversation ON messages (conversation_id, id DESC);
CREATE UNIQUE INDEX messages_sender_client_id ON messages (sender_id, client_id) WHERE client_id IS NOT NULL;

CREATE TABLE conversation_reads (
    conversation_id      BIGINT NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    user_id              BIGINT NOT NULL REFERENCES users (id),
    last_read_message_id BIGINT NOT NULL,
    PRIMARY KEY (conversation_id, user_id)
);

CREATE TABLE user_blocks (
    blocker_id BIGINT      NOT NULL REFERENCES users (id),
    blocked_id BIGINT      NOT NULL REFERENCES users (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);
CREATE INDEX user_blocks_blocked ON user_blocks (blocked_id);

-- Uploads that are stored before they're attached (chat images). EC20: unattached after 24h → deleted.
CREATE TABLE uploads (
    id          BIGSERIAL PRIMARY KEY,
    owner_id    BIGINT       NOT NULL REFERENCES users (id),
    storage_key VARCHAR(200) NOT NULL UNIQUE,
    purpose     VARCHAR(15)  NOT NULL CHECK (purpose IN ('LISTING', 'AVATAR', 'CHAT', 'ARTICLE_COVER')),
    attached_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX uploads_orphans ON uploads (created_at) WHERE attached_at IS NULL;

ALTER TABLE deals ADD CONSTRAINT deals_conversation_fk FOREIGN KEY (conversation_id) REFERENCES conversations (id);
