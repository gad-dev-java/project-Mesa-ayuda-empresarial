package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import dev.gad.helpdesk.ticket.domain.models.Priority;
import java.time.Instant;

public record SlaPolicyResponse(Priority priority, int responseMinutes,
        int resolutionMinutes, Instant updatedAt) {}
