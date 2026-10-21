-- Sales belong to an organization and are permanent: once written, a sale and its lines are never deleted,
-- except together with their organization by identity.purge_organization below. That purge is not exposed by
-- the API (organizations can't be deleted through it): it is run manually in the database.
--
-- The triggers are not a security boundary on their own: whoever owns the tables can disable them or set the
-- flag. In a deployment the application's database role must not own the tables and must have no DELETE on
-- sales.*.

-- Every sale belongs to the organization whose user made it. Its lines inherit it through sale_id.
-- NOT NULL straight away: no sale exists yet (there is no endpoint creating them).
ALTER TABLE sales.sale ADD COLUMN organization_id uuid NOT NULL;

-- a plain DELETE of an organization that has sales fails: use identity.purge_organization
ALTER TABLE sales.sale ADD CONSTRAINT fk_sale_organization
    FOREIGN KEY (organization_id) REFERENCES identity.organizations (id) ON DELETE RESTRICT;

-- serves "sales of an organization, newest first"
CREATE INDEX ix_sale_organization_id_created_at ON sales.sale (organization_id, created_at);

-- Trigger function for permanent tables: rejects DELETE unless the organization purge is running in the
-- current transaction, and always rejects TRUNCATE (the purge never truncates).
-- SQLSTATE restrict_violation (23001), so Spring sees a DataIntegrityViolationException.
CREATE FUNCTION public.forbid_delete() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' AND current_setting('store.purging_organization', true) = 'on' THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION '% on %.% is not allowed: rows are permanent (deleted only with their organization)',
        TG_OP, TG_TABLE_SCHEMA, TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END $$;

CREATE TRIGGER sale_forbid_delete BEFORE DELETE ON sales.sale
    FOR EACH ROW EXECUTE FUNCTION public.forbid_delete();
CREATE TRIGGER sale_forbid_truncate BEFORE TRUNCATE ON sales.sale
    FOR EACH STATEMENT EXECUTE FUNCTION public.forbid_delete();
CREATE TRIGGER line_forbid_delete BEFORE DELETE ON sales.line
    FOR EACH ROW EXECUTE FUNCTION public.forbid_delete();
CREATE TRIGGER line_forbid_truncate BEFORE TRUNCATE ON sales.line
    FOR EACH STATEMENT EXECUTE FUNCTION public.forbid_delete();

-- Deletes the rows of tbl matching cond ($1 = the organization id), after first deleting, recursively, the
-- rows of every table whose foreign key references them. The foreign keys are read from the catalog at run
-- time, so tables added later are purged without changing this function.
-- - Foreign keys ON DELETE SET NULL / SET DEFAULT are not followed: Postgres updates those rows itself.
-- - A cycle of foreign keys (e.g. a self-reference) aborts the purge: there is no safe order to delete in.
-- - Only references towards the organization are followed, never the opposite way (e.g. articles referenced
--   by lines stay).
-- Returns one row per delete executed (a table reached by several paths appears several times).
CREATE FUNCTION identity.purge_rows(tbl regclass, cond text, org_id uuid, path regclass[])
RETURNS TABLE (table_name text, deleted bigint)
LANGUAGE plpgsql AS $$
DECLARE
    tbl_name text;
    fk record;
    n bigint;
BEGIN
    IF tbl = ANY (path) THEN
        RAISE EXCEPTION 'organization purge: cyclic foreign keys (%)', array_to_string(path || tbl, ' -> ');
    END IF;
    SELECT format('%I.%I', ns.nspname, cl.relname) INTO tbl_name
    FROM pg_class cl JOIN pg_namespace ns ON ns.oid = cl.relnamespace
    WHERE cl.oid = tbl;

    FOR fk IN
        SELECT con.conrelid::regclass AS child,
               string_agg(quote_ident(child_att.attname), ', ' ORDER BY k.ord) AS child_cols,
               string_agg(quote_ident(parent_att.attname), ', ' ORDER BY k.ord) AS parent_cols
        FROM pg_constraint con
        CROSS JOIN LATERAL unnest(con.conkey, con.confkey) WITH ORDINALITY AS k(child_attnum, parent_attnum, ord)
        JOIN pg_attribute child_att ON child_att.attrelid = con.conrelid AND child_att.attnum = k.child_attnum
        JOIN pg_attribute parent_att ON parent_att.attrelid = con.confrelid AND parent_att.attnum = k.parent_attnum
        WHERE con.contype = 'f'
          AND con.confrelid = tbl
          AND con.confdeltype IN ('a', 'r', 'c') -- NO ACTION, RESTRICT, CASCADE
        GROUP BY con.oid, con.conrelid, con.conname
        ORDER BY con.conrelid::regclass::text, con.conname
    LOOP
        RETURN QUERY SELECT * FROM identity.purge_rows(fk.child,
            format('(%s) IN (SELECT %s FROM %s WHERE %s)', fk.child_cols, fk.parent_cols, tbl_name, cond),
            org_id, path || tbl);
    END LOOP;

    EXECUTE format('DELETE FROM %s WHERE %s', tbl_name, cond) USING org_id;
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN QUERY SELECT tbl_name, n;
END $$;

-- Deletes the organization together with every row that references it, directly or through other tables
-- (today: identity.users, sales.sale, sales.line), in one transaction: all or nothing.
-- Returns the number of deleted rows per table; nothing is deleted for an unknown id.
-- Manual use: SELECT * FROM identity.purge_organization('<id>');
CREATE FUNCTION identity.purge_organization(org_id uuid)
RETURNS TABLE (table_name text, deleted bigint)
LANGUAGE plpgsql AS $$
BEGIN
    -- blocks concurrent inserts referencing the organization until the purge commits (they then fail)
    PERFORM 1 FROM identity.organizations WHERE id = org_id FOR UPDATE;
    -- transaction-local: lets public.forbid_delete() through, switched off again before returning
    PERFORM set_config('store.purging_organization', 'on', true);
    RETURN QUERY
        SELECT p.table_name, sum(p.deleted)::bigint
        FROM identity.purge_rows('identity.organizations', 'id = $1', org_id, '{}') p
        GROUP BY p.table_name
        ORDER BY p.table_name;
    PERFORM set_config('store.purging_organization', 'off', true);
END $$;

-- Functions are executable by every role (PUBLIC) by default: keep the purge to the owner of the schema.
REVOKE EXECUTE ON FUNCTION identity.purge_rows(regclass, text, uuid, regclass[]) FROM PUBLIC;
REVOKE EXECUTE ON FUNCTION identity.purge_organization(uuid) FROM PUBLIC;
