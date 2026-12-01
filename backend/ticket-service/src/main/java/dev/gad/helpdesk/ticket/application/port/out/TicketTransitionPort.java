package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.dto.TicketStatusChangedEvent;
import dev.gad.helpdesk.ticket.application.dto.TicketTransitionReservation;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketLifecycle;

import java.util.Optional;
import java.util.UUID;

public interface TicketTransitionPort {
    TicketTransitionReservation reserve(UUID actorId, String key, String requestHash);

    Optional<TicketLifecycle> findById(UUID ticketId);

    void save(
            TicketLifecycle before, TicketLifecycle after,
            TicketHistory history, TicketStatusChangedEvent event);

    void complete(UUID actorId, String key, TicketDetailView result);
}
