package dev.gad.helpdesk.ticket.domain.exception;

public final class InvalidTicketTransitionException extends RuntimeException {
    public InvalidTicketTransitionException() {
        super("Transición de estado no permitida");
    }
}
