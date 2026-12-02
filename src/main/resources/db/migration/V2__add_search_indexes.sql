

CREATE EXTENSION IF NOT EXISTS unaccent;
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX idx_posts_title_trgm
ON posts USING GIN (title gin_trgm_ops)
WHERE deleted_at IS NULL;

CREATE INDEX idx_profiles_username_trgm
ON profiles USING GIN (username gin_trgm_ops);

CREATE INDEX idx_profiles_display_name_trgm
ON profiles USING GIN (display_name gin_trgm_ops);

CREATE INDEX idx_tags_name_trgm
ON tags USING GIN (name gin_trgm_ops);


