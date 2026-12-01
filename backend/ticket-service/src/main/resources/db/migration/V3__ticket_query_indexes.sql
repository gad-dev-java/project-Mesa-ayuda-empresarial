CREATE INDEX ticket_requester_page_idx ON ticket (requester_id, created_at DESC, id DESC);
CREATE INDEX ticket_assignee_page_idx ON ticket (assignee_id, created_at DESC, id DESC)
    WHERE assignee_id IS NOT NULL;
CREATE INDEX ticket_status_page_idx ON ticket (status, created_at DESC, id DESC);
CREATE INDEX ticket_priority_page_idx ON ticket (priority, created_at DESC, id DESC);
CREATE INDEX ticket_category_page_idx ON ticket (category_id, created_at DESC, id DESC);
