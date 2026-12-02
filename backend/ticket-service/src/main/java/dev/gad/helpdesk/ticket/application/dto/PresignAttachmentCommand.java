package dev.gad.helpdesk.ticket.application.dto;

import java.util.UUID;

public record PresignAttachmentCommand(UUID ticketId, String fileName,
        String contentType, long sizeBytes) {}
