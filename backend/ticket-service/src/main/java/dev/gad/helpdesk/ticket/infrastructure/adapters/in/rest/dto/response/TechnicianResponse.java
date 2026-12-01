package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import java.util.UUID;

public record TechnicianResponse(UUID id, String displayName) {}
