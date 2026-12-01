package dev.gad.helpdesk.ticket.application.port.out;

import java.util.UUID;

public interface TicketEventPublisherPort {
    void publish(UUID ticketId, String payload);
}
