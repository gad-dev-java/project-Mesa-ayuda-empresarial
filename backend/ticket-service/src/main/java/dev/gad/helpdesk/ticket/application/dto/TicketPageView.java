package dev.gad.helpdesk.ticket.application.dto;

import java.util.List;

public record TicketPageView(List<TicketSummaryView> items, int page, int size, long total) {}
