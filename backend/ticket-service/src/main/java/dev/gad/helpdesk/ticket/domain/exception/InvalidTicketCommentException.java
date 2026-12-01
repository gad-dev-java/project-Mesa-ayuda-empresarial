package dev.gad.helpdesk.ticket.domain.exception;

public class InvalidTicketCommentException extends RuntimeException {
    public InvalidTicketCommentException() {
        super("El comentario debe tener entre 1 y 5000 caracteres no blancos");
    }
}
