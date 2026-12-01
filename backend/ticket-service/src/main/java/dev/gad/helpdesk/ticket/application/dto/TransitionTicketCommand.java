package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import java.util.UUID;

public record TransitionTicketCommand(
        UUID ticketId, TicketStatus newStatus, String reason, long expectedVersion) {}
