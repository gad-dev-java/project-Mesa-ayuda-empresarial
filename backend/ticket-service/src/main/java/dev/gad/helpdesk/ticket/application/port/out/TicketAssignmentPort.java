package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.AssignmentReservation;
import dev.gad.helpdesk.ticket.application.dto.TicketAssignedEvent;
import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.domain.models.TicketAssignment;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;

import java.util.Optional;
import java.util.UUID;

public interface TicketAssignmentPort {
    AssignmentReservation reserve(UUID actorId, String key, String requestHash);

    Optional<TicketAssignment> findById(UUID ticketId);

    void save(TicketAssignment before, TicketAssignment after, TicketHistory history,
            TicketAssignedEvent event);

    void complete(UUID actorId, String key, TicketDetailView result);
}
