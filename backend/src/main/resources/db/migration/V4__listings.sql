CREATE TABLE listings (
    id             BIGSERIAL PRIMARY KEY,
    public_id      UUID         NOT NULL UNIQUE,
    owner_id       BIGINT       NOT NULL REFERENCES users (id),
    type           VARCHAR(10)  NOT NULL CHECK (type IN ('SWAP', 'GIVEAWAY')),
    status         VARCHAR(10)  NOT NULL DEFAULT 'DRAFT'
                   CHECK (status IN ('DRAFT', 'ACTIVE', 'RESERVED', 'COMPLETED', 'ARCHIVED', 'REMOVED')),
    title          VARCHAR(100) NOT NULL,
    description    VARCHAR(2000),
    species_id     BIGINT REFERENCES plant_species (id),
    species_text   VARCHAR(100),
    size           VARCHAR(10)  NOT NULL CHECK (size IN ('SMALL', 'MEDIUM', 'LARGE')),
    pot_included   BOOLEAN      NOT NULL DEFAULT FALSE,
    care_level     VARCHAR(10)  NOT NULL CHECK (care_level IN ('EASY', 'MODERATE', 'EXPERT')),
    light          VARCHAR(20)  NOT NULL CHECK (light IN ('LOW', 'MEDIUM', 'BRIGHT_INDIRECT', 'DIRECT')),
    area_id        BIGINT       NOT NULL REFERENCES areas (id),
    looking_for    VARCHAR(300),
    open_to_offers BOOLEAN      NOT NULL DEFAULT FALSE,
    view_count     BIGINT       NOT NULL DEFAULT 0,
    published_at   TIMESTAMPTZ,
    version        INT          NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- 'simple' config: no stemming, works for Bangla and English alike (PRODUCT_SPEC §5).
    search_vector  TSVECTOR GENERATED ALWAYS AS (
        to_tsvector('simple', title || ' ' || coalesce(description, '') || ' ' || coalesce(species_text, ''))
    ) STORED
);
CREATE INDEX listings_browse ON listings (status, type, area_id, published_at DESC);
CREATE INDEX listings_owner ON listings (owner_id, status);
CREATE INDEX listings_search ON listings USING GIN (search_vector);
CREATE INDEX listings_title_trgm ON listings USING GIN (title gin_trgm_ops);

CREATE TABLE listing_images (
    id          BIGSERIAL PRIMARY KEY,
    listing_id  BIGINT       NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    storage_key VARCHAR(200) NOT NULL,
    thumb_key   VARCHAR(200) NOT NULL,
    width       INT          NOT NULL,
    height      INT          NOT NULL,
    position    INT          NOT NULL
);
CREATE INDEX listing_images_listing ON listing_images (listing_id, position);

CREATE TABLE listing_wanted_species (
    listing_id BIGINT NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    species_id BIGINT NOT NULL REFERENCES plant_species (id),
    PRIMARY KEY (listing_id, species_id)
);

-- Moderation reports (SCHEMA.md). Created now for EC12 auto-reports; user reporting arrives in M6.
CREATE TABLE reports (
    id          BIGSERIAL PRIMARY KEY,
    reporter_id BIGINT REFERENCES users (id),               -- NULL = raised by the system
    target_type VARCHAR(10)  NOT NULL CHECK (target_type IN ('USER', 'LISTING', 'MESSAGE', 'ARTICLE', 'COMMENT', 'DEAL')),
    target_id   BIGINT       NOT NULL,
    reason      VARCHAR(15)  NOT NULL CHECK (reason IN ('SPAM', 'SCAM', 'ABUSE', 'INAPPROPRIATE', 'OTHER')),
    details     VARCHAR(1000),
    status      VARCHAR(10)  NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'ACTIONED', 'DISMISSED')),
    handled_by  BIGINT REFERENCES users (id),
    handled_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX reports_status ON reports (status, created_at);
