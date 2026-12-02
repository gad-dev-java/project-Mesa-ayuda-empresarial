package dev.gad.helpdesk.ticket.domain.exception;

public final class InvalidPriorityChangeException extends RuntimeException {
    public InvalidPriorityChangeException(String message) {
        super(message);
    }
}
