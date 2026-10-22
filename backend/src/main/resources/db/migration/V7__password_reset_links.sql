-- One-time password reset links. A user's manager (whoever may delete the user) creates one and hands it over;
-- the user opens it and sets a new password. Only the SHA-256 of the link's secret is stored, so the table
-- can't be used to reset anyone's password. At most one live link per user: a new one replaces it, and it is
-- deleted when used or when the password changes. The organization purge reaches these rows through the user.
CREATE TABLE identity.password_reset_link (
    id         uuid           NOT NULL,
    user_id    uuid           NOT NULL,
    token_hash varchar(64)    NOT NULL,
    created_at timestamptz(6) NOT NULL,
    expires_at timestamptz(6) NOT NULL,
    CONSTRAINT password_reset_link_pkey PRIMARY KEY (id),
    CONSTRAINT uk_password_reset_link_token_hash UNIQUE (token_hash),
    CONSTRAINT uk_password_reset_link_user UNIQUE (user_id),
    CONSTRAINT ck_password_reset_link_expiry CHECK (expires_at > created_at),
    -- a deleted user's link goes with them
    CONSTRAINT fk_password_reset_link_user FOREIGN KEY (user_id) REFERENCES identity.users (id) ON DELETE CASCADE
);
