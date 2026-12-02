package dev.gad.helpdesk.ticket.domain.exception;

public final class InvalidSlaPolicyException extends RuntimeException {
    public InvalidSlaPolicyException(String message) {
        super(message);
    }
}
