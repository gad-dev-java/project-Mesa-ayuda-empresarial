package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.exception.AttachmentFailure;
import dev.gad.helpdesk.ticket.application.exception.InvalidMetricsRangeException;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.domain.exception.InvalidAssignmentException;
import dev.gad.helpdesk.ticket.domain.exception.InvalidPriorityChangeException;
import dev.gad.helpdesk.ticket.domain.exception.InvalidTicketCommentException;
import dev.gad.helpdesk.ticket.domain.exception.InvalidSlaPolicyException;
import dev.gad.helpdesk.ticket.domain.exception.InvalidTicketException;
import dev.gad.helpdesk.ticket.domain.exception.InvalidTicketTransitionException;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.ApiErrorResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

@RestControllerAdvice
public class TicketExceptionHandler {
    @ExceptionHandler(InvalidMetricsRangeException.class)
    ResponseEntity<ApiErrorResponse> invalidMetricsRange(InvalidMetricsRangeException error) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse("INVALID_METRICS_RANGE", error.getMessage(), Instant.now()));
    }

    @ExceptionHandler(AttachmentFailure.class)
    ResponseEntity<ApiErrorResponse> attachmentFailure(AttachmentFailure error) {
        HttpStatus status = switch (error.reason()) {
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case UNPROCESSABLE -> HttpStatus.UNPROCESSABLE_CONTENT;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case CONFLICT -> HttpStatus.CONFLICT;
            case STORAGE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        return ResponseEntity.status(status).body(new ApiErrorResponse(
                error.reason().name(), error.getMessage(), Instant.now()));
    }

    @ExceptionHandler(InvalidSlaPolicyException.class)
    ResponseEntity<ApiErrorResponse> invalidSlaPolicy(InvalidSlaPolicyException error) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse("INVALID_SLA_POLICY", error.getMessage(), Instant.now()));
    }

    @ExceptionHandler(TicketFailure.class)
    ResponseEntity<ApiErrorResponse> ticketFailure(TicketFailure error) {
        HttpStatus status =
                switch (error.reason()) {
                    case INVALID_INPUT, INVALID_QUERY, INVALID_IDEMPOTENCY_KEY, INVALID_CATEGORY ->
                            HttpStatus.BAD_REQUEST;
                    case INVALID_REQUESTER -> HttpStatus.UNAUTHORIZED;
                    case INACTIVE_CATEGORY, INVALID_TECHNICIAN -> HttpStatus.UNPROCESSABLE_CONTENT;
                    case IDEMPOTENCY_CONFLICT, INCOMPLETE_IDEMPOTENCY, ASSIGNMENT_CONFLICT,
                            TRANSITION_CONFLICT, PRIORITY_CONFLICT, COMMENT_CONFLICT ->
                            HttpStatus.CONFLICT;
                    case MISSING_SLA_POLICY, DIRECTORY_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
                    case NOT_FOUND -> HttpStatus.NOT_FOUND;
                    case FORBIDDEN -> HttpStatus.FORBIDDEN;
                };
        return ResponseEntity.status(status)
                .body(
                        new ApiErrorResponse(
                                error.reason().name(), error.getMessage(), Instant.now()));
    }

    @ExceptionHandler(InvalidTicketException.class)
    ResponseEntity<ApiErrorResponse> invalidTicket(InvalidTicketException error) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse("INVALID_TICKET", error.getMessage(), Instant.now()));
    }

    @ExceptionHandler(InvalidAssignmentException.class)
    ResponseEntity<ApiErrorResponse> invalidAssignment(InvalidAssignmentException error) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiErrorResponse("ASSIGNMENT_CONFLICT", error.getMessage(), Instant.now()));
    }

    @ExceptionHandler(InvalidTicketTransitionException.class)
    ResponseEntity<ApiErrorResponse> invalidTransition(InvalidTicketTransitionException error) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiErrorResponse("TRANSITION_CONFLICT", error.getMessage(), Instant.now()));
    }

    @ExceptionHandler(InvalidPriorityChangeException.class)
    ResponseEntity<ApiErrorResponse> invalidPriorityChange(InvalidPriorityChangeException error) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiErrorResponse("PRIORITY_CONFLICT", error.getMessage(), Instant.now()));
    }

    @ExceptionHandler(InvalidTicketCommentException.class)
    ResponseEntity<ApiErrorResponse> invalidComment(InvalidTicketCommentException error) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse("INVALID_COMMENT", error.getMessage(), Instant.now()));
    }
}
