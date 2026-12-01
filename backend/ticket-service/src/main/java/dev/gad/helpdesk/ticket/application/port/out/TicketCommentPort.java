package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.CommentReservation;
import dev.gad.helpdesk.ticket.domain.models.TicketComment;
import dev.gad.helpdesk.ticket.domain.models.TicketLifecycle;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface TicketCommentPort {
    Optional<TicketLifecycle> lockTicket(UUID ticketId);
    CommentReservation reserve(UUID actorId, String key, String requestHash);
    void save(TicketComment comment, TicketLifecycle ticket, boolean firstResponse, List<UUID> recipients);
    void complete(UUID actorId, String key, TicketComment comment);
}
