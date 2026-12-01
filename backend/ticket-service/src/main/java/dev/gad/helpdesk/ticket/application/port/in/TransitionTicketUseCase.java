package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.dto.TransitionTicketCommand;
import java.util.Set;
import java.util.UUID;

public interface TransitionTicketUseCase {
    TicketDetailView transition(TransitionTicketCommand command, String key, UUID actorId, Set<String> roles);
}
