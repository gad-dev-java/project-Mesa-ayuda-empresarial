package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.Priority;

import java.util.UUID;

public record ChangeTicketPriorityCommand(
        UUID ticketId, Priority priority, String reason, long expectedVersion) {}
