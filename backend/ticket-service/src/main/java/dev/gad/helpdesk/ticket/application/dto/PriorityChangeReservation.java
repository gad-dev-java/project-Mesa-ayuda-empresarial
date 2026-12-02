package dev.gad.helpdesk.ticket.application.dto;

public record PriorityChangeReservation(
        boolean fresh, String requestHash, TicketDetailView result) {}
