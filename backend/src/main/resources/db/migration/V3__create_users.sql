-- Users of the store (operators). Table name "users" because "user" is reserved in Postgres.
-- role: SUPER_ADMIN (only one, no organization), ADMIN or REGULAR (both with an organization).
-- token_version: incremented on every password change; JWTs carrying an older version are rejected (logout).
CREATE TABLE identity.users (
    id              uuid         NOT NULL,
    name            varchar(255) NOT NULL,
    surname         varchar(255) NOT NULL,
    username        varchar(255) NOT NULL,
    password_hash   varchar(255) NOT NULL,
    role            varchar(20)  NOT NULL,
    organization_id uuid,
    token_version   integer      NOT NULL DEFAULT 0,
    CONSTRAINT users_pkey PRIMARY KEY (id),
    -- the application stores usernames trimmed and lower-cased (User.normalizeUsername); this index serves
    -- the exact-match lookups on that stored value
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT ck_users_role CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'REGULAR')),
    -- the SUPER_ADMIN is above all organizations, everybody else must belong to one
    CONSTRAINT ck_users_organization CHECK ((role = 'SUPER_ADMIN') = (organization_id IS NULL)),
    -- users are always deleted explicitly before their organization, never by a hidden cascade
    CONSTRAINT fk_users_organization FOREIGN KEY (organization_id) REFERENCES identity.organizations (id) ON DELETE RESTRICT
);

-- Usernames are case-insensitive. Backstop: uniqueness ignoring case, even for a row written without going
-- through the application.
CREATE UNIQUE INDEX uk_users_username_lower ON identity.users (lower(username));

-- At most one SUPER_ADMIN.
CREATE UNIQUE INDEX uk_users_single_super_admin ON identity.users (role) WHERE role = 'SUPER_ADMIN';

CREATE INDEX ix_users_organization_id ON identity.users (organization_id);
