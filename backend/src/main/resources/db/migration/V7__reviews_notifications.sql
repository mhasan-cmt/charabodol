-- EC13: a review stays hidden (revealed_at NULL) until both sides rated or the 14-day window closed.
CREATE TABLE reviews (
    id          BIGSERIAL PRIMARY KEY,
    deal_id     BIGINT      NOT NULL REFERENCES deals (id),
    reviewer_id BIGINT      NOT NULL REFERENCES users (id),
    reviewee_id BIGINT      NOT NULL REFERENCES users (id),
    rating      SMALLINT    NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment     VARCHAR(1000),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    revealed_at TIMESTAMPTZ,
    UNIQUE (deal_id, reviewer_id),
    CHECK (reviewer_id <> reviewee_id)
);
CREATE INDEX reviews_reviewee ON reviews (reviewee_id, created_at DESC) WHERE revealed_at IS NOT NULL;

CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id),
    type       VARCHAR(40) NOT NULL,
    payload    JSONB,
    read_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX notifications_user ON notifications (user_id, read_at, created_at DESC);

-- Last message each person was emailed about, so the "unread for 30 minutes" mail goes out once per batch.
CREATE TABLE unread_message_emails (
    conversation_id BIGINT NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    user_id         BIGINT NOT NULL REFERENCES users (id),
    message_id      BIGINT NOT NULL,
    PRIMARY KEY (conversation_id, user_id)
);
