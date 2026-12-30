package com.example.pagination.exception;

import com.example.pagination.exception.BadRequestException;
import com.example.pagination.exception.InvalidCursorException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import java.time.Instant;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({BadRequestException.class, InvalidCursorException.class})
    public ResponseEntity<ApiError> handleBadRequest(RuntimeException exception) {
        return response(exception.getMessage());
    }

    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            HandlerMethodValidationException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            org.springframework.validation.BindException.class,
            jakarta.validation.ConstraintViolationException.class
    })
    public ResponseEntity<ApiError> handleInvalidParameters(Exception exception) {
        return response("Invalid request parameter");
    }

    private ResponseEntity<ApiError> response(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ApiError(Instant.now(), message));
    }

    public record ApiError(Instant timestamp, String message) {
    }
}
