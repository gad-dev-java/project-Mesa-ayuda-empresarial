package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.dto.TicketPageView;
import dev.gad.helpdesk.ticket.application.dto.TicketQuery;
import java.util.Set;
import java.util.UUID;

public interface QueryTicketsUseCase {
    TicketPageView list(TicketQuery query, UUID actorId, Set<String> roles);

    TicketDetailView get(UUID ticketId, UUID actorId, Set<String> roles);
}
