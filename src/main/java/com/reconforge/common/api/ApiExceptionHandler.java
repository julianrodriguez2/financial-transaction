package com.reconforge.common.api;

import com.reconforge.importing.application.DuplicateUploadException;
import com.reconforge.importing.application.ImportNotFoundException;
import com.reconforge.importing.application.ImportStateException;
import com.reconforge.importing.application.UploadRateLimitExceededException;
import com.reconforge.importing.application.UploadRejectedException;
import com.reconforge.importing.application.UploadTooLargeException;
import com.reconforge.matching.application.MatchingRuleNotFoundException;
import com.reconforge.matching.application.MatchingRuleStateException;
import com.reconforge.reconciliation.application.ReconciliationNotFoundException;
import com.reconforge.reconciliation.application.ReconciliationResultNotFoundException;
import com.reconforge.reconciliation.application.ReconciliationStateException;
import com.reconforge.reconciliation.application.ResolutionStateException;
import com.reconforge.security.RequestCorrelationFilter;
import com.reconforge.security.authentication.InvalidCredentialsException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice
public class ApiExceptionHandler {

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ProblemDetail> handleAccessDenied(
      AccessDeniedException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(
            problem(
                HttpStatus.FORBIDDEN,
                "You do not have permission to perform this action.",
                request));
  }

  @ExceptionHandler({
    DataIntegrityViolationException.class,
    ObjectOptimisticLockingFailureException.class
  })
  ResponseEntity<ProblemDetail> handleConcurrentConflict(
      Exception exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            problem(
                HttpStatus.CONFLICT,
                "The request conflicts with the current resource state.",
                request));
  }

  @ExceptionHandler(ReconciliationResultNotFoundException.class)
  ResponseEntity<ProblemDetail> handleReconciliationResultNotFound(
      ReconciliationResultNotFoundException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(problem(HttpStatus.NOT_FOUND, exception.getMessage(), request));
  }

  @ExceptionHandler(ResolutionStateException.class)
  ResponseEntity<ProblemDetail> handleResolutionState(
      ResolutionStateException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(problem(HttpStatus.CONFLICT, exception.getMessage(), request));
  }

  @ExceptionHandler(ReconciliationNotFoundException.class)
  ResponseEntity<ProblemDetail> handleReconciliationNotFound(
      ReconciliationNotFoundException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(problem(HttpStatus.NOT_FOUND, exception.getMessage(), request));
  }

  @ExceptionHandler(ReconciliationStateException.class)
  ResponseEntity<ProblemDetail> handleReconciliationState(
      ReconciliationStateException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(problem(HttpStatus.CONFLICT, exception.getMessage(), request));
  }

  @ExceptionHandler(MatchingRuleNotFoundException.class)
  ResponseEntity<ProblemDetail> handleMatchingRuleNotFound(
      MatchingRuleNotFoundException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(problem(HttpStatus.NOT_FOUND, exception.getMessage(), request));
  }

  @ExceptionHandler(MatchingRuleStateException.class)
  ResponseEntity<ProblemDetail> handleMatchingRuleState(
      MatchingRuleStateException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(problem(HttpStatus.CONFLICT, exception.getMessage(), request));
  }

  @ExceptionHandler(ImportStateException.class)
  ResponseEntity<ProblemDetail> handleImportState(
      ImportStateException exception, HttpServletRequest request) {
    ProblemDetail problem = problem(HttpStatus.CONFLICT, exception.getMessage(), request);
    problem.setTitle("Import state conflict");
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  ResponseEntity<ProblemDetail> handleMultipartSizeExceeded(
      MaxUploadSizeExceededException exception, HttpServletRequest request) {
    ProblemDetail problem =
        problem(
            HttpStatus.PAYLOAD_TOO_LARGE,
            "The uploaded file exceeds the request size limit.",
            request);
    problem.setTitle("Upload rejected");
    problem.setProperty("code", "UPLOAD_TOO_LARGE");
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(problem);
  }

  @ExceptionHandler({
    MissingServletRequestPartException.class,
    MethodArgumentTypeMismatchException.class
  })
  ResponseEntity<ProblemDetail> handleMalformedUploadRequest(
      Exception exception, HttpServletRequest request) {
    ProblemDetail problem =
        problem(HttpStatus.BAD_REQUEST, "The upload request is invalid.", request);
    problem.setTitle("Upload rejected");
    problem.setProperty("code", "INVALID_UPLOAD_REQUEST");
    return ResponseEntity.badRequest().body(problem);
  }

  @ExceptionHandler(DuplicateUploadException.class)
  ResponseEntity<ProblemDetail> handleDuplicateUpload(
      DuplicateUploadException exception, HttpServletRequest request) {
    ProblemDetail problem = problem(HttpStatus.CONFLICT, exception.getMessage(), request);
    problem.setTitle("Duplicate upload");
    problem.setProperty("existingImportId", exception.getExistingImportId());
    problem.setProperty("sourceType", exception.getSourceType());
    problem.setProperty("checksum", exception.getChecksum());
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
  }

  @ExceptionHandler(UploadTooLargeException.class)
  ResponseEntity<ProblemDetail> handleUploadTooLarge(
      UploadTooLargeException exception, HttpServletRequest request) {
    ProblemDetail problem = problem(HttpStatus.PAYLOAD_TOO_LARGE, exception.getMessage(), request);
    problem.setTitle("Upload rejected");
    problem.setProperty("code", exception.getCode());
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(problem);
  }

  @ExceptionHandler(UploadRejectedException.class)
  ResponseEntity<ProblemDetail> handleUploadRejected(
      UploadRejectedException exception, HttpServletRequest request) {
    ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    problem.setTitle("Upload rejected");
    problem.setProperty("code", exception.getCode());
    return ResponseEntity.badRequest().body(problem);
  }

  @ExceptionHandler(UploadRateLimitExceededException.class)
  ResponseEntity<ProblemDetail> handleUploadRateLimit(
      UploadRateLimitExceededException exception, HttpServletRequest request) {
    ProblemDetail problem = problem(HttpStatus.TOO_MANY_REQUESTS, exception.getMessage(), request);
    problem.setTitle("Upload rate limit exceeded");
    problem.setProperty("code", "UPLOAD_RATE_LIMITED");
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(problem);
  }

  @ExceptionHandler(ImportNotFoundException.class)
  ResponseEntity<ProblemDetail> handleImportNotFound(
      ImportNotFoundException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(problem(HttpStatus.NOT_FOUND, exception.getMessage(), request));
  }

  @ExceptionHandler(InvalidCredentialsException.class)
  ResponseEntity<ProblemDetail> handleInvalidCredentials(
      InvalidCredentialsException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(problem(HttpStatus.UNAUTHORIZED, "Invalid email or password.", request));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ProblemDetail> handleValidation(
      MethodArgumentNotValidException exception, HttpServletRequest request) {
    Map<String, String> errors = new LinkedHashMap<>();
    for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
      errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
    }
    ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Request validation failed.", request);
    problem.setTitle("Validation failed");
    problem.setProperty("errors", errors);
    return ResponseEntity.badRequest().body(problem);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<ProblemDetail> handleIllegalArgument(
      IllegalArgumentException exception, HttpServletRequest request) {
    return ResponseEntity.badRequest()
        .body(problem(HttpStatus.BAD_REQUEST, "The request is invalid.", request));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ProblemDetail> handleUnexpected(Exception exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(problem(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.", request));
  }

  private ProblemDetail problem(HttpStatusCode status, String detail, HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setInstance(URI.create(request.getRequestURI()));
    problem.setProperty("code", stableCode(status));
    Object requestId = request.getAttribute(RequestCorrelationFilter.REQUEST_ID_ATTRIBUTE);
    if (requestId instanceof String value) {
      problem.setProperty("requestId", value);
    }
    return problem;
  }

  private String stableCode(HttpStatusCode status) {
    return switch (status.value()) {
      case 400 -> "INVALID_REQUEST";
      case 401 -> "UNAUTHENTICATED";
      case 403 -> "FORBIDDEN";
      case 404 -> "NOT_FOUND";
      case 409 -> "CONFLICT";
      case 413 -> "PAYLOAD_TOO_LARGE";
      case 429 -> "RATE_LIMITED";
      default -> "INTERNAL_ERROR";
    };
  }
}
