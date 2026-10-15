-- Adds login credentials to users. Existing rows have no credentials, so the columns are added as nullable,
-- backfilled, and only then made NOT NULL.
ALTER TABLE users ADD COLUMN username varchar(255);
ALTER TABLE users ADD COLUMN password_hash varchar(255);

-- Existing users get:
--  * a generated username "name.surname.<first 8 hex chars of id>" (lowercase, whitespace removed),
--    which they can change later with PATCH /users/{id};
--  * a placeholder hash that is not a valid BCrypt hash, so no password can ever match it:
--    these users must be given a password (PATCH /users/{id}) before they can log in.
UPDATE users
SET username      = lower(regexp_replace(name || '.' || surname, '\s+', '', 'g')) || '.' || left(id::text, 8),
    password_hash = '{bcrypt}!no-password-set'
WHERE username IS NULL;

ALTER TABLE users
    ALTER COLUMN username SET NOT NULL,
    ALTER COLUMN password_hash SET NOT NULL;

ALTER TABLE users ADD CONSTRAINT uk_users_username UNIQUE (username);
