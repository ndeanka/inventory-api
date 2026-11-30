package com.ndeanka.inventory.config;

import com.ndeanka.inventory.common.ApiError;
import com.ndeanka.inventory.common.ConflictException;
import com.ndeanka.inventory.common.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ApiError> notFound(
      ResourceNotFoundException ex, HttpServletRequest request) {
    return error(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI(), List.of());
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ApiError> forbidden(HttpServletRequest request) {
    return error(
        HttpStatus.FORBIDDEN,
        "You do not have permission to perform this action",
        request.getRequestURI(),
        List.of());
  }

  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<ApiError> conflict(ConflictException ex, HttpServletRequest request) {
    return error(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI(), List.of());
  }

  @ExceptionHandler({DataIntegrityViolationException.class, OptimisticLockingFailureException.class})
  public ResponseEntity<ApiError> staleOrDuplicate(Exception ex, HttpServletRequest request) {
    log.warn("Write conflict on {} {}", request.getMethod(), request.getRequestURI(), ex);
    return error(
        HttpStatus.CONFLICT,
        "The item was changed or already exists. Reload and try again.",
        request.getRequestURI(),
        List.of());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> validation(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    List<String> details = ex.getBindingResult().getFieldErrors().stream()
        .map(err -> err.getField() + ": " + err.getDefaultMessage())
        .toList();
    return error(HttpStatus.BAD_REQUEST, "Validation failed", request.getRequestURI(), details);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiError> unreadableBody(HttpServletRequest request) {
    return error(
        HttpStatus.BAD_REQUEST,
        "Request body is missing or malformed",
        request.getRequestURI(),
        List.of());
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ApiError> badParameter(
      MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
    return error(
        HttpStatus.BAD_REQUEST,
        "Invalid value for '" + ex.getName() + "'",
        request.getRequestURI(),
        List.of());
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> fallback(Exception ex, HttpServletRequest request) {
    if (ex instanceof ResponseStatusException statusError && statusError.getReason() != null) {
      return error(
          HttpStatus.valueOf(statusError.getStatusCode().value()),
          statusError.getReason(),
          request.getRequestURI(),
          List.of());
    }
    if (ex instanceof ErrorResponse mvcError) {
      return fromStatus(mvcError.getStatusCode(), request);
    }
    log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), ex);
    return error(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "Unexpected error",
        request.getRequestURI(),
        List.of());
  }

  private static ResponseEntity<ApiError> fromStatus(
      HttpStatusCode code, HttpServletRequest request) {
    HttpStatus status = HttpStatus.valueOf(code.value());
    return error(status, status.getReasonPhrase(), request.getRequestURI(), List.of());
  }

  private static ResponseEntity<ApiError> error(
      HttpStatus status, String message, String path, List<String> details) {
    ApiError body = new ApiError(
        Instant.now(), status.value(), status.getReasonPhrase(), message, path, details);
    return ResponseEntity.status(status).body(body);
  }
}
