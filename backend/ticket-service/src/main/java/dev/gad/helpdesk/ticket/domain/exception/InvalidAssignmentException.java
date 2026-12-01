package dev.gad.helpdesk.ticket.domain.exception;

public final class InvalidAssignmentException extends RuntimeException {
    public InvalidAssignmentException(String message) {
        super(message);
    }
}
