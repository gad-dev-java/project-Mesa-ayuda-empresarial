package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.ChangeTicketPriorityCommand;
import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;

import java.util.Set;
import java.util.UUID;

public interface ChangeTicketPriorityUseCase {
    TicketDetailView changePriority(
            ChangeTicketPriorityCommand command, String key, UUID actorId, Set<String> roles);
}
