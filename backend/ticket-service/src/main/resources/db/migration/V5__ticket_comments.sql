CREATE TABLE ticket_comment (
    id UUID PRIMARY KEY,
    ticket_id UUID NOT NULL REFERENCES ticket(id) ON DELETE RESTRICT,
    author_id UUID NOT NULL,
    body VARCHAR(5000) NOT NULL CHECK (char_length(btrim(body)) BETWEEN 1 AND 5000),
    visibility VARCHAR(8) NOT NULL CHECK (visibility IN ('PUBLIC', 'INTERNAL')),
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX ticket_comment_ticket_created_idx ON ticket_comment (ticket_id, created_at, id);
