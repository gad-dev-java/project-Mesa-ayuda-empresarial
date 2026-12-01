package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.AssignTicketCommand;
import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import java.util.Set;
import java.util.UUID;

public interface AssignTicketUseCase {
    TicketDetailView assign(AssignTicketCommand command, String key, UUID actorId, Set<String> roles);
}
