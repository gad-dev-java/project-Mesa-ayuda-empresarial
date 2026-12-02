package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.SlaPolicyView;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.SlaPolicy;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SlaPolicyPort {
    Optional<SlaPolicy> findByPriority(Priority priority);

    List<SlaPolicyView> findAll();

    SlaPolicyView upsert(SlaPolicy policy, Instant updatedAt);
}
