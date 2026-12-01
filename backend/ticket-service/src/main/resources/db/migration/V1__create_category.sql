CREATE TABLE category (
    id UUID PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT ck_category_name_length CHECK (char_length(name) BETWEEN 2 AND 80),
    CONSTRAINT ck_category_name_trimmed CHECK (name = btrim(name))
);

CREATE UNIQUE INDEX uq_category_name_ci ON category (lower(btrim(name)));
