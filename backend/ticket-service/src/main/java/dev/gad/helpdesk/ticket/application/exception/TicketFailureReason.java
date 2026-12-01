package dev.gad.helpdesk.ticket.application.exception;

public enum TicketFailureReason {
    INVALID_INPUT,
    INVALID_IDEMPOTENCY_KEY,
    INVALID_REQUESTER,
    INVALID_CATEGORY,
    INACTIVE_CATEGORY,
    IDEMPOTENCY_CONFLICT,
    INCOMPLETE_IDEMPOTENCY,
    MISSING_SLA_POLICY,
    FORBIDDEN
}
