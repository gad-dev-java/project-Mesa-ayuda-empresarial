package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.TicketComment;

public record CommentReservation(boolean fresh, String requestHash, TicketComment result) {}
