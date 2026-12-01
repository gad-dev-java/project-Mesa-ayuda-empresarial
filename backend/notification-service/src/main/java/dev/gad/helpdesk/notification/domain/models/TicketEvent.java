package dev.gad.helpdesk.notification.domain.models;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record TicketEvent(UUID eventId, int schemaVersion, String eventType, Instant occurredAt,
        UUID ticketId, UUID actorUserId, List<UUID> recipientUserIds, Map<String, Object> data) {}
