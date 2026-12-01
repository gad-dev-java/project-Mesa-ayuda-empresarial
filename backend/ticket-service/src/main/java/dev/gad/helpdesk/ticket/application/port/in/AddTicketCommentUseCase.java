package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.AddCommentCommand;
import dev.gad.helpdesk.ticket.domain.models.TicketComment;
import java.util.Set;
import java.util.UUID;

public interface AddTicketCommentUseCase {
    TicketComment add(AddCommentCommand command, String key, UUID actorId, Set<String> roles);
}
