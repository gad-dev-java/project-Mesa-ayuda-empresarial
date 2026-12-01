package dev.gad.helpdesk.ticket.domain.exception;

public final class InvalidTicketException extends RuntimeException {
    public InvalidTicketException(String message) {
        super(message);
    }
}
