-- Articles of an organization, next to the common ones.
-- organization_id NULL = a common article (the sample catalog), seen by every organization and changed by nobody
-- through the API; otherwise the article belongs to that organization, whose ADMINs create, edit and delete it.
-- stock NULL = unlimited (common articles only); an organization's article always has a stock, never below 0,
-- lowered by every sale closed with it.
ALTER TABLE sales.article
    ADD COLUMN organization_id uuid,
    ADD COLUMN stock integer,
    -- a plain DELETE of an organization that has articles fails: use identity.purge_organization (V2)
    ADD CONSTRAINT fk_article_organization FOREIGN KEY (organization_id) REFERENCES identity.organizations (id) ON DELETE RESTRICT,
    ADD CONSTRAINT ck_article_stock CHECK (stock >= 0),
    ADD CONSTRAINT ck_article_stock_required CHECK (organization_id IS NULL OR stock IS NOT NULL);

-- Codes are unique within an organization and among the common articles, no longer across the whole table.
ALTER TABLE sales.article DROP CONSTRAINT uk_article_code;
ALTER TABLE sales.article ADD CONSTRAINT uk_article_organization_code UNIQUE (organization_id, code);
CREATE UNIQUE INDEX uk_article_common_code ON sales.article (code) WHERE organization_id IS NULL;
-- serves the catalog's keyset order (code, then id: codes repeat across organizations)
CREATE INDEX ix_article_code_id ON sales.article (code, article_id);

-- Last number used for the generated codes of an organization's articles (A-000001, A-000002, ...): taken
-- atomically by an upsert, never reused, also after a delete.
CREATE TABLE sales.article_code_counter (
    organization_id uuid    NOT NULL,
    last_number     integer NOT NULL,
    CONSTRAINT article_code_counter_pkey PRIMARY KEY (organization_id),
    CONSTRAINT ck_article_code_counter_last_number CHECK (last_number > 0),
    CONSTRAINT fk_article_code_counter_organization FOREIGN KEY (organization_id) REFERENCES identity.organizations (id) ON DELETE RESTRICT
);
