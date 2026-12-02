package dev.gad.helpdesk.ticket.application.exception;

public final class AttachmentFailure extends RuntimeException {
    private final AttachmentFailureReason reason;

    private AttachmentFailure(AttachmentFailureReason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public AttachmentFailureReason reason() {
        return reason;
    }

    public static AttachmentFailure invalidInput() {
        return new AttachmentFailure(AttachmentFailureReason.INVALID_INPUT, "Datos del adjunto inválidos");
    }

    public static AttachmentFailure unprocessable() {
        return new AttachmentFailure(AttachmentFailureReason.UNPROCESSABLE,
                "Tipo, tamaño o cantidad de adjuntos no permitido");
    }

    public static AttachmentFailure notFound() {
        return new AttachmentFailure(AttachmentFailureReason.NOT_FOUND, "Adjunto no encontrado");
    }

    public static AttachmentFailure forbidden() {
        return new AttachmentFailure(AttachmentFailureReason.FORBIDDEN, "Permiso insuficiente");
    }

    public static AttachmentFailure conflict() {
        return new AttachmentFailure(AttachmentFailureReason.CONFLICT,
                "La subida no está completa, expiró o el ticket está cerrado");
    }

    public static AttachmentFailure storageUnavailable() {
        return new AttachmentFailure(AttachmentFailureReason.STORAGE_UNAVAILABLE,
                "Almacenamiento de adjuntos no disponible");
    }
}
