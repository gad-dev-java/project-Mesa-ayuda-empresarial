CREATE TABLE processed_event (
    event_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE notification (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES processed_event(event_id) ON DELETE RESTRICT,
    recipient_id UUID NOT NULL,
    ticket_id UUID NOT NULL,
    type VARCHAR(40) NOT NULL,
    text VARCHAR(160) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    read_at TIMESTAMPTZ,
    UNIQUE (event_id, recipient_id)
);
CREATE INDEX notification_recipient_created_idx
    ON notification (recipient_id, created_at DESC, id DESC);
CREATE INDEX notification_recipient_unread_idx
    ON notification (recipient_id, created_at DESC, id DESC) WHERE read_at IS NULL;
