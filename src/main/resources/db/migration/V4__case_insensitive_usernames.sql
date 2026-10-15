-- Usernames are case-insensitive: the application stores them trimmed and lower-cased (User.normalizeUsername)
-- and looks them up the same way. Normalize existing rows; if two of them only differed by case, the existing
-- unique constraint makes this UPDATE (and so the migration) fail, to be resolved by hand.
UPDATE users
SET username = lower(btrim(username))
WHERE username <> lower(btrim(username));

-- Backstop: uniqueness ignoring case, even for a row written without going through the application.
-- (uk_users_username stays: its index serves the exact-match lookups on the stored, normalized value.)
CREATE UNIQUE INDEX uk_users_username_lower ON users (lower(username));
