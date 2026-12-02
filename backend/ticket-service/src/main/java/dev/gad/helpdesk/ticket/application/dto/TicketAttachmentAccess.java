package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.TicketStatus;
import java.util.UUID;

public record TicketAttachmentAccess(UUID id, UUID requesterId, UUID assigneeId,
        TicketStatus status) {}
