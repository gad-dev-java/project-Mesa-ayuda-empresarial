package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import java.util.List;

public record SessionResponse(String userId, List<String> roles) {}
