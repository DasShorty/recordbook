package de.dasshorty.recordbook.exceptions;

import io.jsonwebtoken.JwtException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        var field = ex.getFieldError() != null ? ex.getFieldError().getField() : "unknown";
        var message = ex.getFieldError() != null ? ex.getFieldError().getDefaultMessage() : "Validation error";
        return ApiProblemDetails.fromException(HttpStatus.BAD_REQUEST, message, field, ex);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        return ApiProblemDetails.fromException(HttpStatus.BAD_REQUEST, "Invalid request", ex);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleIllegalState(IllegalStateException ex) {
        return ApiProblemDetails.fromException(HttpStatus.CONFLICT, "Invalid state", ex);
    }

    @ExceptionHandler(JwtException.class)
    public ProblemDetail handleJwt(JwtException ex) {
        return ApiProblemDetails.fromException(HttpStatus.UNAUTHORIZED, "Invalid token", ex);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ProblemDetail handleForbidden(ForbiddenException ex) {
        return ApiProblemDetails.fromException(HttpStatus.FORBIDDEN, "Forbidden", ex);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        var message = ex.getMessage();
        if (message != null && message.toLowerCase().contains("email")) {
            return ApiProblemDetails.fromException(HttpStatus.CONFLICT, "User with this email already exists", ex);
        }
        return ApiProblemDetails.fromException(HttpStatus.CONFLICT, "Entry is still referenced by other data", ex);
    }

    @ExceptionHandler(MissingTokenException.class)
    public ProblemDetail handleMissingTokenException(MissingTokenException ex) {
        return ApiProblemDetails.fromException(HttpStatus.UNAUTHORIZED, "Missing Token", ex);
    }

}
