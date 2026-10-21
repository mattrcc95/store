-- Catalog of sellable articles, filled beforehand; sales only reference them.
CREATE TABLE sales.article (
    article_id  uuid           NOT NULL,
    code        varchar(255)   NOT NULL,
    description varchar(255)   NOT NULL,
    price       numeric(12, 2) NOT NULL,
    CONSTRAINT article_pkey PRIMARY KEY (article_id),
    CONSTRAINT uk_article_code UNIQUE (code),
    CONSTRAINT ck_article_price CHECK (price >= 0)
);

-- Article search (GET /articles?q=): case-insensitive "contains" (ILIKE '%term%') on description and code.
-- pg_trgm (bundled with Postgres, trusted: no superuser needed) lets these GIN indexes serve such patterns from
-- 3 typed characters on; shorter terms scan the table, which is still cheap at catalog size.
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;
CREATE INDEX ix_article_description_trgm ON sales.article USING gin (description public.gin_trgm_ops);
CREATE INDEX ix_article_code_trgm ON sales.article USING gin (code public.gin_trgm_ops);

-- Sale header; its lines live in sales.line. Every sale belongs to the organization whose user made it; its
-- lines belong to it through sale_id.
CREATE TABLE sales.sale (
    sale_id         uuid         NOT NULL,
    organization_id uuid         NOT NULL,
    created_at      timestamp(6) NOT NULL,
    CONSTRAINT sale_pkey PRIMARY KEY (sale_id),
    -- a plain DELETE of an organization that has sales fails: use identity.purge_organization (V2)
    CONSTRAINT fk_sale_organization FOREIGN KEY (organization_id) REFERENCES identity.organizations (id) ON DELETE RESTRICT
);

-- serves "sales of an organization, newest first"
CREATE INDEX ix_sale_organization_id_created_at ON sales.sale (organization_id, created_at);

-- Lines of a sale: each belongs to exactly one sale and sells exactly one article.
-- price_at_sale_time: the article price at sale time (later article price changes don't touch past sales).
-- total: price_at_sale_time * quantity, computed by the application (Line.setQuantity).
CREATE TABLE sales.line (
    line_id            uuid           NOT NULL,
    sale_id            uuid           NOT NULL,
    article_id         uuid           NOT NULL,
    position           integer        NOT NULL,
    quantity           integer        NOT NULL,
    price_at_sale_time numeric(12, 2) NOT NULL,
    total              numeric(14, 2) NOT NULL,
    CONSTRAINT line_pkey PRIMARY KEY (line_id),
    CONSTRAINT ck_line_quantity CHECK (quantity > 0),
    -- lines are part of their sale: deleting the sale deletes them
    CONSTRAINT fk_line_sale FOREIGN KEY (sale_id) REFERENCES sales.sale (sale_id) ON DELETE CASCADE,
    -- an article that has been sold can't be deleted
    CONSTRAINT fk_line_article FOREIGN KEY (article_id) REFERENCES sales.article (article_id) ON DELETE RESTRICT
);

CREATE INDEX ix_line_sale_id ON sales.line (sale_id);
CREATE INDEX ix_line_article_id ON sales.line (article_id);
