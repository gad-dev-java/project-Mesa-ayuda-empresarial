package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import java.util.UUID;

public record CategoryResponse(UUID id, String name, boolean active) {}
