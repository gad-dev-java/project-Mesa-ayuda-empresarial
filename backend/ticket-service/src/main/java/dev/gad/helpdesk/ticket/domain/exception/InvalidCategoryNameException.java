package dev.gad.helpdesk.ticket.domain.exception;

public final class InvalidCategoryNameException extends RuntimeException {
    public InvalidCategoryNameException() {
        super("Nombre de categoría inválido");
    }
}
