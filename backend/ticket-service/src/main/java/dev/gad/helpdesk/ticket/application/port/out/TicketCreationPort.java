package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.IdempotencyReservation;
import dev.gad.helpdesk.ticket.application.dto.TicketCreatedEvent;
import dev.gad.helpdesk.ticket.application.dto.TicketCreationResult;

import java.util.UUID;

public interface TicketCreationPort {
    IdempotencyReservation reserve(UUID requesterId, String key, String requestHash);

    void save(TicketCreationResult result, TicketCreatedEvent event);

    void complete(UUID requesterId, String key, TicketCreationResult result);
}
