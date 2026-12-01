package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketComment;

import java.util.List;

public record TicketDetailView(
        TicketSummaryView summary, String description, List<TicketComment> comments,
        List<TicketHistory> history) {}
