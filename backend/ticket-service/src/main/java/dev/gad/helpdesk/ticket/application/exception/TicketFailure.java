package dev.gad.helpdesk.ticket.application.exception;

public final class TicketFailure extends RuntimeException {
    private final TicketFailureReason reason;

    private TicketFailure(TicketFailureReason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public TicketFailureReason reason() {
        return reason;
    }

    public static TicketFailure invalidInput() {
        return new TicketFailure(TicketFailureReason.INVALID_INPUT, "Solicitud de ticket inválida");
    }

    public static TicketFailure invalidQuery() {
        return new TicketFailure(TicketFailureReason.INVALID_QUERY, "Parámetros de consulta inválidos");
    }

    public static TicketFailure notFound() {
        return new TicketFailure(TicketFailureReason.NOT_FOUND, "Ticket no encontrado");
    }

    public static TicketFailure invalidKey() {
        return new TicketFailure(
                TicketFailureReason.INVALID_IDEMPOTENCY_KEY, "Idempotency-Key inválida");
    }

    public static TicketFailure invalidRequester() {
        return new TicketFailure(TicketFailureReason.INVALID_REQUESTER, "Identidad inválida");
    }

    public static TicketFailure invalidCategory() {
        return new TicketFailure(TicketFailureReason.INVALID_CATEGORY, "Categoría inexistente");
    }

    public static TicketFailure inactiveCategory() {
        return new TicketFailure(TicketFailureReason.INACTIVE_CATEGORY, "Categoría inactiva");
    }

    public static TicketFailure idempotencyConflict() {
        return new TicketFailure(
                TicketFailureReason.IDEMPOTENCY_CONFLICT,
                "La clave de idempotencia ya se usó con otra solicitud");
    }

    public static TicketFailure incompleteIdempotency() {
        return new TicketFailure(
                TicketFailureReason.INCOMPLETE_IDEMPOTENCY,
                "La solicitud anterior no está completa");
    }

    public static TicketFailure missingSlaPolicy() {
        return new TicketFailure(
                TicketFailureReason.MISSING_SLA_POLICY, "Falta la política SLA de esta prioridad");
    }

    public static TicketFailure forbidden() {
        return new TicketFailure(TicketFailureReason.FORBIDDEN, "Permiso insuficiente");
    }
}
