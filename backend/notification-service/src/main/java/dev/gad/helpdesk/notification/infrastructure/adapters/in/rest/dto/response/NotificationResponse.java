package dev.gad.helpdesk.notification.infrastructure.adapters.in.rest.dto.response;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, UUID ticketId, String type, String text,
        Instant createdAt, Instant readAt) {}
