-- Organizations group the store users; every user except the single SUPER_ADMIN belongs to exactly one.
CREATE TABLE organizations (
    id   uuid         NOT NULL,
    name varchar(100) NOT NULL,
    CONSTRAINT organizations_pkey PRIMARY KEY (id),
    CONSTRAINT uk_organizations_name UNIQUE (name)
);

-- role: SUPER_ADMIN (only one, no organization), ADMIN or REGULAR (both with an organization).
-- token_version: incremented on every password change; JWTs carrying an older version are rejected (logout).
ALTER TABLE users ADD COLUMN role varchar(20);
ALTER TABLE users ADD COLUMN organization_id uuid;
ALTER TABLE users ADD COLUMN token_version integer NOT NULL DEFAULT 0;

-- Users created before this migration have neither role nor organization: they become REGULAR members
-- of an "unassigned" organization, which is only created when such users exist.
INSERT INTO organizations (id, name)
SELECT gen_random_uuid(), 'unassigned'
WHERE EXISTS (SELECT 1 FROM users WHERE role IS NULL);

UPDATE users
SET role            = 'REGULAR',
    organization_id = (SELECT id FROM organizations WHERE name = 'unassigned')
WHERE role IS NULL;

ALTER TABLE users ALTER COLUMN role SET NOT NULL;

ALTER TABLE users
    ADD CONSTRAINT ck_users_role CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'REGULAR')),
    -- the SUPER_ADMIN is above all organizations, everybody else must belong to one
    ADD CONSTRAINT ck_users_organization CHECK ((role = 'SUPER_ADMIN') = (organization_id IS NULL)),
    -- users are always deleted explicitly before their organization, never by a hidden cascade
    ADD CONSTRAINT fk_users_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT;

-- At most one SUPER_ADMIN.
CREATE UNIQUE INDEX uk_users_single_super_admin ON users (role) WHERE role = 'SUPER_ADMIN';

CREATE INDEX ix_users_organization_id ON users (organization_id);
