package com.reservehub.catalog.error;

import com.reservehub.catalog.security.IdentityHeaderFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String TYPE_BASE = "https://errors.internal/catalog/";

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, "validation-error", "Request validation failed", detail, request);
    }

    @ExceptionHandler(LocationNotFoundException.class)
    public ProblemDetail handleLocationNotFound(LocationNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "room-slot-not-found", "Location not found", ex.getMessage(), request);
    }

    @ExceptionHandler(RoomSlotNotFoundException.class)
    public ProblemDetail handleRoomSlotNotFound(RoomSlotNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "room-slot-not-found", "Room or slot not found", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateRoomException.class)
    public ProblemDetail handleDuplicateRoom(DuplicateRoomException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "duplicate-room-name", "Room already exists", ex.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ProblemDetail handleForbidden(ForbiddenException ex, HttpServletRequest request) {
        return build(HttpStatus.FORBIDDEN, "forbidden", "Access denied", ex.getMessage(), request);
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ProblemDetail handleUnauthorized(UnauthorizedException ex, HttpServletRequest request) {
        return build(HttpStatus.UNAUTHORIZED, "unauthorized", "Authentication required", ex.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "validation-error", "Invalid request", ex.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Unexpected server error",
                "An unexpected error occurred. Please try again.", request);
    }

    private ProblemDetail build(HttpStatus status, String typeSuffix, String title, String detail, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(TYPE_BASE + typeSuffix));
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("requestId", MDC.get(IdentityHeaderFilter.MDC_REQUEST_ID));
        problem.setProperty("timestamp", Instant.now().toString());
        return problem;
    }
}
