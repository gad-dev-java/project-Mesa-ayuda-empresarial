package dev.gad.helpdesk.notification.application.exception;

public final class NotificationFailure extends RuntimeException {
    private final String code;

    private NotificationFailure(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() { return code; }

    public static NotificationFailure invalidQuery() {
        return new NotificationFailure("INVALID_QUERY", "Parámetros de consulta inválidos");
    }

    public static NotificationFailure notFound() {
        return new NotificationFailure("NOT_FOUND", "Notificación no encontrada");
    }

    public static NotificationFailure invalidUser() {
        return new NotificationFailure("INVALID_USER", "Identidad inválida");
    }
}
