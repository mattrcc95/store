-- Users of the store (operators). Same shape Hibernate generated before Flyway was introduced,
-- so existing databases can be baselined at V1.
CREATE TABLE users (
    id      uuid         NOT NULL,
    name    varchar(255) NOT NULL,
    surname varchar(255) NOT NULL,
    CONSTRAINT users_pkey PRIMARY KEY (id)
);
