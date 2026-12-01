package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.dto.TicketPageView;
import dev.gad.helpdesk.ticket.application.dto.TicketQuery;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface TicketQueryPort {
    TicketPageView findPage(TicketQuery query, UUID actorId, Set<String> roles);

    Optional<TicketDetailView> findById(UUID ticketId, boolean includeInternal);
}
