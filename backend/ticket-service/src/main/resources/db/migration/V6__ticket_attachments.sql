CREATE TABLE attachment (
    id UUID PRIMARY KEY,
    ticket_id UUID NOT NULL REFERENCES ticket(id) ON DELETE RESTRICT,
    uploader_id UUID NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(32) NOT NULL CHECK (content_type IN ('image/png', 'image/jpeg', 'application/pdf')),
    declared_size BIGINT NOT NULL CHECK (declared_size BETWEEN 1 AND 10485760),
    actual_size BIGINT,
    object_key VARCHAR(255) NOT NULL UNIQUE,
    state VARCHAR(16) NOT NULL CHECK (state IN ('PENDING', 'READY', 'REJECTED')),
    created_at TIMESTAMPTZ NOT NULL,
    upload_expires_at TIMESTAMPTZ NOT NULL,
    ready_at TIMESTAMPTZ,
    CONSTRAINT attachment_ready_fields CHECK (
        (state = 'READY' AND actual_size IS NOT NULL AND ready_at IS NOT NULL)
        OR (state <> 'READY' AND actual_size IS NULL AND ready_at IS NULL)
    )
);
CREATE INDEX attachment_ticket_state_created_idx
    ON attachment (ticket_id, state, created_at, id);
