-- Blog (M7): articles, categories, tags, comments. STATE_MACHINES §3.

CREATE TABLE article_categories (
    id      BIGSERIAL PRIMARY KEY,
    slug    VARCHAR(60)  NOT NULL UNIQUE,
    name_bn VARCHAR(100) NOT NULL,
    name_en VARCHAR(100) NOT NULL
);

INSERT INTO article_categories (slug, name_en, name_bn) VALUES
('plant-care', 'Plant care', 'গাছের যত্ন'),
('indoor-plants', 'Indoor plants', 'ঘরের গাছ'),
('rooftop-garden', 'Rooftop & balcony', 'ছাদ ও বারান্দা বাগান'),
('propagation', 'Propagation', 'চারা তৈরি'),
('pests-diseases', 'Pests & diseases', 'পোকামাকড় ও রোগ'),
('soil-fertilizer', 'Soil & fertilizer', 'মাটি ও সার'),
('swap-stories', 'Swap stories', 'বিনিময়ের গল্প');

CREATE TABLE articles (
    id           BIGSERIAL PRIMARY KEY,
    public_id    UUID         NOT NULL UNIQUE,
    author_id    BIGINT       NOT NULL REFERENCES users (id),
    slug         VARCHAR(100) NOT NULL UNIQUE,
    language     VARCHAR(2)   NOT NULL CHECK (language IN ('bn', 'en')),
    title        VARCHAR(150) NOT NULL,
    excerpt      VARCHAR(300),
    body_json    JSONB,
    body_html    TEXT,
    cover_key    VARCHAR(200),
    category_id  BIGINT REFERENCES article_categories (id),
    status       VARCHAR(15)  NOT NULL DEFAULT 'DRAFT'
                 CHECK (status IN ('DRAFT', 'PENDING_REVIEW', 'PUBLISHED', 'REJECTED', 'UNPUBLISHED')),
    review_note  VARCHAR(1000),
    reviewed_by  BIGINT REFERENCES users (id),
    published_at TIMESTAMPTZ,
    view_count   BIGINT       NOT NULL DEFAULT 0,
    version      INT          NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- 'simple' config: no stemming, works for Bangla and English alike (PRODUCT_SPEC §5).
    search_vector TSVECTOR GENERATED ALWAYS AS (
        to_tsvector('simple', title || ' ' || coalesce(excerpt, ''))
    ) STORED
);
CREATE INDEX articles_browse ON articles (status, language, published_at DESC);
CREATE INDEX articles_author ON articles (author_id, updated_at DESC);
CREATE INDEX articles_search ON articles USING GIN (search_vector);
CREATE INDEX articles_title_trgm ON articles USING GIN (title gin_trgm_ops);

-- EC29: slugs an article used to have; GET /articles/{old} answers 301 to the current one.
CREATE TABLE article_slug_redirects (
    slug       VARCHAR(100) PRIMARY KEY,
    article_id BIGINT       NOT NULL REFERENCES articles (id) ON DELETE CASCADE
);

-- EC36: every approve/reject decision, so earlier review notes survive a resubmission.
CREATE TABLE article_reviews (
    id          BIGSERIAL PRIMARY KEY,
    article_id  BIGINT      NOT NULL REFERENCES articles (id) ON DELETE CASCADE,
    reviewer_id BIGINT      NOT NULL REFERENCES users (id),
    decision    VARCHAR(10) NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED')),
    note        VARCHAR(1000),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX article_reviews_article ON article_reviews (article_id, created_at);

CREATE TABLE tags (
    id   BIGSERIAL PRIMARY KEY,
    slug VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(30) NOT NULL
);

CREATE TABLE article_tags (
    article_id BIGINT NOT NULL REFERENCES articles (id) ON DELETE CASCADE,
    tag_id     BIGINT NOT NULL REFERENCES tags (id),
    PRIMARY KEY (article_id, tag_id)
);
CREATE INDEX article_tags_tag ON article_tags (tag_id);

CREATE TABLE article_comments (
    id         BIGSERIAL PRIMARY KEY,
    article_id BIGINT        NOT NULL REFERENCES articles (id) ON DELETE CASCADE,
    author_id  BIGINT        NOT NULL REFERENCES users (id),
    body       VARCHAR(1000) NOT NULL,
    hidden     BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX article_comments_article ON article_comments (article_id, created_at);
