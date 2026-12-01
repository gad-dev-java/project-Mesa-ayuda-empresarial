package dev.gad.helpdesk.ticket.application.dto;

public record TicketTransitionReservation(
        boolean fresh, String requestHash, TicketDetailView result) {}
