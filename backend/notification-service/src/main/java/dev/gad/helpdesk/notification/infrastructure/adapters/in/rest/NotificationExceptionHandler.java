package dev.gad.helpdesk.notification.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.notification.application.exception.NotificationFailure;
import dev.gad.helpdesk.notification.infrastructure.adapters.in.rest.dto.response.ApiErrorResponse;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class NotificationExceptionHandler {
    @ExceptionHandler(NotificationFailure.class)
    ResponseEntity<ApiErrorResponse> handle(NotificationFailure error) {
        HttpStatus status = switch (error.code()) {
            case "INVALID_QUERY" -> HttpStatus.BAD_REQUEST;
            case "INVALID_USER" -> HttpStatus.UNAUTHORIZED;
            case "NOT_FOUND" -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(
                new ApiErrorResponse(error.code(), error.getMessage(), Instant.now()));
    }
}
