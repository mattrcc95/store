-- Article search (GET /articles?q=): case-insensitive "contains" (ILIKE '%term%') on description and code.
-- pg_trgm (bundled with Postgres, trusted: no superuser needed) lets these GIN indexes serve such patterns from
-- 3 typed characters on; shorter terms scan the table, which is still cheap at catalog size.
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;
CREATE INDEX ix_article_description_trgm ON sales.article USING gin (description public.gin_trgm_ops);
CREATE INDEX ix_article_code_trgm ON sales.article USING gin (code public.gin_trgm_ops);
