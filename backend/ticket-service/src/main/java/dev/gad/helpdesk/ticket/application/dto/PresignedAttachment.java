package dev.gad.helpdesk.ticket.application.dto;

import java.util.UUID;

public record PresignedAttachment(UUID attachmentId, TemporaryUrl upload) {}
