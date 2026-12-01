package dev.gad.helpdesk.ticket.application.dto;

public record AssignmentReservation(
        boolean fresh, String requestHash, TicketDetailView result) {}
