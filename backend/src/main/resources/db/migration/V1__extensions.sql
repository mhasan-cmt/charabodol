-- Extensions required by later milestones (SCHEMA.md): citext for emails, pg_trgm for Bangla search.
CREATE EXTENSION IF NOT EXISTS citext;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
