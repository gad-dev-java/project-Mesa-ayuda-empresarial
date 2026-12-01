package dev.gad.helpdesk.ticket.application.exception;

public final class CategoryFailure extends RuntimeException {
    private final CategoryFailureReason reason;

    private CategoryFailure(CategoryFailureReason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public CategoryFailureReason reason() {
        return reason;
    }

    public static CategoryFailure duplicateName() {
        return new CategoryFailure(CategoryFailureReason.DUPLICATE_NAME, "La categoría ya existe");
    }

    public static CategoryFailure notFound() {
        return new CategoryFailure(CategoryFailureReason.NOT_FOUND, "Categoría no encontrada");
    }

    public static CategoryFailure forbidden() {
        return new CategoryFailure(CategoryFailureReason.FORBIDDEN, "Permiso insuficiente");
    }
}
