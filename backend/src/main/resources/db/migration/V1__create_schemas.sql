-- One schema per module, matching the Java packages (com.example.store.<module>). Flyway's own history table
-- stays in "public": there is one migration history for the whole database.
-- Cross-schema foreign keys are allowed (single database, single application).
CREATE SCHEMA identity; -- users, organizations
CREATE SCHEMA sales;
