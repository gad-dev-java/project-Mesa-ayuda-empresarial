package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import java.util.UUID;

public record TicketQuery(
        TicketStatus status,
        Priority priority,
        UUID categoryId,
        String text,
        boolean breached,
        int page,
        int size) {}
