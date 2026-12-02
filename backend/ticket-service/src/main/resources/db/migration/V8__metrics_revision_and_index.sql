CREATE TABLE ticket_metrics_revision (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    revision BIGINT NOT NULL DEFAULT 0
);
INSERT INTO ticket_metrics_revision (id, revision) VALUES (1, 0);

CREATE FUNCTION bump_ticket_metrics_revision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE'
       AND NEW.status IS NOT DISTINCT FROM OLD.status
       AND NEW.priority IS NOT DISTINCT FROM OLD.priority
       AND NEW.resolved_at IS NOT DISTINCT FROM OLD.resolved_at
       AND NEW.response_breached IS NOT DISTINCT FROM OLD.response_breached
       AND NEW.resolution_breached IS NOT DISTINCT FROM OLD.resolution_breached THEN
        RETURN NEW;
    END IF;
    UPDATE ticket_metrics_revision SET revision = revision + 1 WHERE id = 1;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER ticket_metrics_revision_trigger
AFTER INSERT OR UPDATE OR DELETE ON ticket
FOR EACH ROW EXECUTE FUNCTION bump_ticket_metrics_revision();

CREATE INDEX ticket_metrics_created_status_priority_idx
ON ticket (created_at, status, priority)
INCLUDE (resolved_at, response_breached, resolution_breached);
