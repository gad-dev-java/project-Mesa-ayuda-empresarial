package dev.gad.helpdesk.notification.domain.models;

import java.time.Instant;
import java.util.UUID;

public record Notification(UUID id, UUID recipientId, UUID ticketId, String type,
        String text, Instant createdAt, Instant readAt) {}
