package com.smartgiclaims.api.error;

import com.smartgiclaims.application.DuplicatePolicyException;
import com.smartgiclaims.application.IdempotencyConflictException;
import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiExceptionHandler {
  private final Clock clock;

  ApiExceptionHandler(Clock clock) {
    this.clock = clock;
  }

  @ExceptionHandler(IdempotencyConflictException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError idempotencyConflict(IdempotencyConflictException exception) {
    return new ApiError("IDEMPOTENCY_CONFLICT", exception.getMessage(), clock.instant());
  }

  @ExceptionHandler(DuplicatePolicyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError duplicatePolicy(DuplicatePolicyException exception) {
    return new ApiError("DUPLICATE_POLICY", exception.getMessage(), clock.instant());
  }

  @ExceptionHandler(NoSuchElementException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  ApiError notFound(NoSuchElementException exception) {
    return new ApiError("NOT_FOUND", "Requested resource was not found", clock.instant());
  }

  @ExceptionHandler(IllegalStateException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError invalidState(IllegalStateException exception) {
    return new ApiError(
        "INVALID_STATE", "Operation is not valid in the current state", clock.instant());
  }

  @ExceptionHandler(AccessDeniedException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  ApiError forbidden(AccessDeniedException exception) {
    return new ApiError("FORBIDDEN", "The authenticated actor is not permitted", clock.instant());
  }

  @ExceptionHandler({MethodArgumentNotValidException.class, ConstraintViolationException.class})
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ApiError invalidRequest(Exception exception) {
    return new ApiError("INVALID_REQUEST", "Request validation failed", clock.instant());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  ApiError illegalArgument(IllegalArgumentException exception) {
    String message = exception.getMessage();
    if (message == null || message.isBlank()) {
      message = "Request validation failed";
    }
    return new ApiError("INVALID_REQUEST", message, clock.instant());
  }
}
