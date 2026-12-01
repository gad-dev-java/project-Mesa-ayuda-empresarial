package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.CreateTicketCommand;
import dev.gad.helpdesk.ticket.application.dto.TicketCreationResult;
import java.util.Set;
import java.util.UUID;

public interface CreateTicketUseCase {
    TicketCreationResult create(CreateTicketCommand command, String key, UUID requesterId, Set<String> roles);
}
