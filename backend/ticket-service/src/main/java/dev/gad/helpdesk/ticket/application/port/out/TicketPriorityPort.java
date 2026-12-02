package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.PriorityChangeReservation;
import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketPriorityChange;

import java.util.Optional;
import java.util.UUID;

public interface TicketPriorityPort {
    PriorityChangeReservation reserve(UUID actorId, String key, String requestHash);

    Optional<TicketPriorityChange> lockById(UUID ticketId);

    void save(TicketPriorityChange before, TicketPriorityChange after, TicketHistory history);

    void complete(UUID actorId, String key, TicketDetailView result);
}
