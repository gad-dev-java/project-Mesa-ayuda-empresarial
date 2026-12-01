package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.Ticket;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;

public record TicketCreationResult(Ticket ticket, TicketHistory history) {}
