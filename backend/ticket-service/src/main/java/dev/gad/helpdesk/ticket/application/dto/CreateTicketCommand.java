package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.Priority;

import java.util.UUID;

public record CreateTicketCommand(
        String title, String description, UUID categoryId, Priority priority) {}
