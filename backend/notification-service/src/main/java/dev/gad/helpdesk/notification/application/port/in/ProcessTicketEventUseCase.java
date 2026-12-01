package dev.gad.helpdesk.notification.application.port.in;

import dev.gad.helpdesk.notification.domain.models.TicketEvent;

public interface ProcessTicketEventUseCase {
    void process(TicketEvent event);
}
