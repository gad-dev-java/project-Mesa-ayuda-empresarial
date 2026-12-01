package dev.gad.helpdesk.ticket.application.dto;

import java.util.UUID;

public record PendingOutboxEvent(UUID id, UUID ticketId, String payload) {}
