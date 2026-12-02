package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.Priority;
import java.time.Instant;

public record SlaPolicyView(Priority priority, int responseMinutes, int resolutionMinutes, Instant updatedAt) {}
