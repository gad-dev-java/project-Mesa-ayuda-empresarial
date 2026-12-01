package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import java.util.List;

public record TicketPageResponse(List<TicketSummaryResponse> items, int page, int size, long total) {}
