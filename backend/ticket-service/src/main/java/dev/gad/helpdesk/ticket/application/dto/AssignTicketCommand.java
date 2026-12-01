package dev.gad.helpdesk.ticket.application.dto;

import java.util.UUID;

public record AssignTicketCommand(UUID ticketId, UUID assigneeId, long expectedVersion) {}
