CREATE TABLE sla_policy (
    priority VARCHAR(16) PRIMARY KEY CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    response_minutes INTEGER NOT NULL CHECK (response_minutes > 0),
    resolution_minutes INTEGER NOT NULL CHECK (resolution_minutes >= response_minutes),
    updated_at TIMESTAMPTZ NOT NULL
);

INSERT INTO sla_policy (priority, response_minutes, resolution_minutes, updated_at) VALUES
    ('LOW', 240, 2880, CURRENT_TIMESTAMP),
    ('MEDIUM', 120, 1440, CURRENT_TIMESTAMP),
    ('HIGH', 60, 480, CURRENT_TIMESTAMP),
    ('CRITICAL', 15, 120, CURRENT_TIMESTAMP);

CREATE TABLE ticket (
    id UUID PRIMARY KEY,
    title VARCHAR(150) NOT NULL CHECK (char_length(btrim(title)) BETWEEN 5 AND 150),
    description TEXT NOT NULL CHECK (char_length(btrim(description)) BETWEEN 10 AND 10000),
    status VARCHAR(24) NOT NULL CHECK (status IN ('NEW', 'ASSIGNED', 'IN_PROGRESS', 'WAITING_FOR_USER', 'RESOLVED', 'CLOSED')),
    priority VARCHAR(16) NOT NULL CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    category_id UUID NOT NULL REFERENCES category(id) ON DELETE RESTRICT,
    requester_id UUID NOT NULL,
    assignee_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    response_sla_minutes INTEGER NOT NULL CHECK (response_sla_minutes > 0),
    resolution_sla_minutes INTEGER NOT NULL CHECK (resolution_sla_minutes >= response_sla_minutes),
    response_due_at TIMESTAMPTZ NOT NULL,
    resolution_due_at TIMESTAMPTZ NOT NULL,
    first_responded_at TIMESTAMPTZ,
    resolved_at TIMESTAMPTZ,
    response_breached BOOLEAN NOT NULL DEFAULT FALSE,
    resolution_breached BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX ticket_requester_created_idx ON ticket (requester_id, created_at DESC);
CREATE INDEX ticket_category_idx ON ticket (category_id);

CREATE TABLE ticket_history (
    id UUID PRIMARY KEY,
    ticket_id UUID NOT NULL REFERENCES ticket(id) ON DELETE RESTRICT,
    actor_id UUID NOT NULL,
    action VARCHAR(40) NOT NULL,
    old_value VARCHAR(255),
    new_value VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX ticket_history_ticket_created_idx ON ticket_history (ticket_id, created_at);

CREATE TABLE outbox_event (
    id UUID PRIMARY KEY,
    ticket_id UUID NOT NULL REFERENCES ticket(id) ON DELETE RESTRICT,
    event_type VARCHAR(40) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);
CREATE INDEX outbox_event_unpublished_idx ON outbox_event (created_at) WHERE published_at IS NULL;

CREATE TABLE idempotency_request (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    operation VARCHAR(40) NOT NULL,
    request_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL CHECK (char_length(request_hash) = 64),
    response_body JSONB,
    created_at TIMESTAMPTZ NOT NULL,
    UNIQUE (user_id, operation, request_key)
);
