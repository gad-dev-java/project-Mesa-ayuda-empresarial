package dev.gad.helpdesk.ticket.application.dto;

public record IdempotencyReservation(
        boolean fresh, String requestHash, TicketCreationResult result) {}
