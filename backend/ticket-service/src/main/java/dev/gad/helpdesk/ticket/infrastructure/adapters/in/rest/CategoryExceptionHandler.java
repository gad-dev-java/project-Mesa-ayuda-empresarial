package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.exception.CategoryFailure;
import dev.gad.helpdesk.ticket.domain.exception.InvalidCategoryNameException;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.ApiErrorResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;

@RestControllerAdvice
public class CategoryExceptionHandler {
    @ExceptionHandler(CategoryFailure.class)
    ResponseEntity<ApiErrorResponse> categoryFailure(CategoryFailure error) {
        HttpStatus status =
                switch (error.reason()) {
                    case DUPLICATE_NAME -> HttpStatus.CONFLICT;
                    case NOT_FOUND -> HttpStatus.NOT_FOUND;
                    case FORBIDDEN -> HttpStatus.FORBIDDEN;
                };
        return ResponseEntity.status(status)
                .body(
                        new ApiErrorResponse(
                                error.reason().name(), error.getMessage(), Instant.now()));
    }

    @ExceptionHandler(InvalidCategoryNameException.class)
    ResponseEntity<ApiErrorResponse> invalidCategoryName(InvalidCategoryNameException error) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse("INVALID_NAME", error.getMessage(), Instant.now()));
    }

    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingRequestHeaderException.class
    })
    ResponseEntity<ApiErrorResponse> invalidRequest(Exception error) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse("BAD_REQUEST", "Solicitud inválida", Instant.now()));
    }
}
