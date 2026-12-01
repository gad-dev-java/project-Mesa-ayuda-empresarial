package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.SlaPolicy;

import java.util.Optional;

public interface SlaPolicyPort {
    Optional<SlaPolicy> findByPriority(Priority priority);
}
