CREATE INDEX ticket_response_due_pending_idx ON ticket (response_due_at, id)
    WHERE response_breached = FALSE;
CREATE INDEX ticket_resolution_due_pending_idx ON ticket (resolution_due_at, id)
    WHERE resolution_breached = FALSE;
CREATE UNIQUE INDEX ticket_history_sla_breach_once_idx ON ticket_history (ticket_id, new_value)
    WHERE action = 'SLA_BREACHED';
