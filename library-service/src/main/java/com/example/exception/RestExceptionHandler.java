package com.example.library.exception;
import com.example.library.controller.AopDemoController;
import com.example.library.controller.AsyncDemoController;
import com.example.library.controller.BookReportRestController;
import com.example.library.controller.AdminRestController;
import com.example.library.controller.BookRestController;
import com.example.library.controller.CatalogImportController;
import com.example.library.controller.CatalogInsightController;
import com.example.library.controller.HistoryController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@RestControllerAdvice(assignableTypes = {BookRestController.class, AdminRestController.class, AopDemoController.class,
        BookReportRestController.class, AsyncDemoController.class, CatalogInsightController.class,
        CatalogImportController.class, HistoryController.class})
public class RestExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(RestExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ProblemDetail handleDuplicate(DuplicateResourceException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }
    @ExceptionHandler(RateLimitExceededException.class)
    public ProblemDetail handleRateLimit(RateLimitExceededException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
    }
    @ExceptionHandler(RemoteDataNotFoundException.class)
    public ProblemDetail handleRemoteNotFound(RemoteDataNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(RemoteServiceUnavailableException.class)
    public ProblemDetail handleRemoteUnavailable(RemoteServiceUnavailableException ex) {
        log.warn("Remote catalog service unavailable: {}", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }

    @ExceptionHandler(RemoteCircuitOpenException.class)
    public ProblemDetail handleRemoteCircuitOpen(RemoteCircuitOpenException ex) {
        log.warn("Remote catalog call rejected by open circuit breaker: {}", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }

    @ExceptionHandler(InvalidImportFileException.class)
    public ProblemDetail handleInvalidImportFile(InvalidImportFileException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler({ImportFileNotFoundException.class, ImportExecutionNotFoundException.class})
    public ProblemDetail handleImportNotFound(RuntimeException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ImportConflictException.class)
    public ProblemDetail handleImportConflict(ImportConflictException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, details);
    }

    // Сюди потрапляє AccessDeniedException, який кидає @PreAuthorize (рівень методу)
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        log.warn("@PreAuthorize denied access: {}", ex.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                "Denied by method security (@PreAuthorize): ADMIN role required");
    }

    // Пул потоків і черга переповнені: явне рішення - 503 + Retry-After, а не випадкова 500
    @ExceptionHandler(TaskRejectedException.class)
    public ResponseEntity<ProblemDetail> handleTaskRejected(TaskRejectedException ex) {
        log.warn("Async executor rejected a task: {}", ex.getMessage());
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Server is busy, please try again later");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "5")
                .body(body);
    }
}
