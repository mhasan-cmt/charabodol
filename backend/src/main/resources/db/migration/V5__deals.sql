CREATE TABLE deals (
    id                     BIGSERIAL PRIMARY KEY,
    public_id              UUID         NOT NULL UNIQUE,
    type                   VARCHAR(10)  NOT NULL CHECK (type IN ('SWAP', 'GIVEAWAY')),
    status                 VARCHAR(10)  NOT NULL CHECK (status IN
                           ('PROPOSED', 'ACCEPTED', 'SCHEDULED', 'COMPLETED', 'DECLINED', 'WITHDRAWN', 'EXPIRED', 'CANCELLED')),
    target_listing_id      BIGINT       NOT NULL REFERENCES listings (id),
    offered_listing_id     BIGINT REFERENCES listings (id),           -- SWAP only
    owner_id               BIGINT       NOT NULL REFERENCES users (id),
    requester_id           BIGINT       NOT NULL REFERENCES users (id),
    conversation_id        BIGINT,                                    -- FK added with conversations (M5)
    message                VARCHAR(500),
    decline_reason         VARCHAR(300),
    cancel_reason          VARCHAR(300),
    cancelled_by           BIGINT REFERENCES users (id),
    handover_method        VARCHAR(10) CHECK (handover_method IN ('MEETUP', 'PICKUP', 'DROPOFF')),
    handover_place         VARCHAR(200),
    handover_at            TIMESTAMPTZ,
    handover_proposed_by   BIGINT REFERENCES users (id),
    handover_confirmed_at  TIMESTAMPTZ,
    owner_confirmed_at     TIMESTAMPTZ,
    requester_confirmed_at TIMESTAMPTZ,
    expires_at             TIMESTAMPTZ  NOT NULL,
    accepted_at            TIMESTAMPTZ,
    completed_at           TIMESTAMPTZ,
    version                INT          NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK ((type = 'SWAP') = (offered_listing_id IS NOT NULL)),
    CHECK (owner_id <> requester_id)
);
-- One open deal per requester per listing (STATE_MACHINES §2); also the double-tap backstop (EC03).
CREATE UNIQUE INDEX deals_one_open_per_pair ON deals (target_listing_id, requester_id)
    WHERE status IN ('PROPOSED', 'ACCEPTED', 'SCHEDULED');
CREATE INDEX deals_expiry ON deals (status, expires_at);
CREATE INDEX deals_owner ON deals (owner_id, status, updated_at DESC);
CREATE INDEX deals_requester ON deals (requester_id, status, updated_at DESC);
CREATE INDEX deals_target ON deals (target_listing_id, status);
CREATE INDEX deals_offered ON deals (offered_listing_id, status) WHERE offered_listing_id IS NOT NULL;

CREATE TABLE deal_events (
    id          BIGSERIAL PRIMARY KEY,
    deal_id     BIGINT      NOT NULL REFERENCES deals (id) ON DELETE CASCADE,
    actor_id    BIGINT REFERENCES users (id),                         -- NULL = system
    from_status VARCHAR(10),                                          -- NULL on creation
    to_status   VARCHAR(10) NOT NULL,
    payload     JSONB,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX deal_events_deal ON deal_events (deal_id, id);
