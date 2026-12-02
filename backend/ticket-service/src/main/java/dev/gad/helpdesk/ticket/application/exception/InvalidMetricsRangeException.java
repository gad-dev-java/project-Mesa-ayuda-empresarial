package dev.gad.helpdesk.ticket.application.exception;

public class InvalidMetricsRangeException extends RuntimeException {
    public InvalidMetricsRangeException() {
        super("El rango de fechas no es válido");
    }
}
