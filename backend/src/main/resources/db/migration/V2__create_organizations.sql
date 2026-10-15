-- Organizations group the store users; every user except the single SUPER_ADMIN belongs to exactly one.
CREATE TABLE identity.organizations (
    id   uuid         NOT NULL,
    name varchar(100) NOT NULL,
    CONSTRAINT organizations_pkey PRIMARY KEY (id),
    CONSTRAINT uk_organizations_name UNIQUE (name)
);
