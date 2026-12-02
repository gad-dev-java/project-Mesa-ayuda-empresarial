package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.domain.models.SlaBreachCandidate;
import dev.gad.helpdesk.ticket.domain.models.SlaBreachKind;
import java.time.Instant;
import java.util.List;

public interface SlaBreachPort {
    List<SlaBreachCandidate> lockDue(Instant now, int limit);

    void record(SlaBreachCandidate candidate, SlaBreachKind kind, Instant occurredAt);
}
