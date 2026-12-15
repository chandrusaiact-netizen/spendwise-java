package com.spendwise.common;

import com.spendwise.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.DatabindException;

import java.util.List;

/** Turns every exception into the same JSON error shape and never leaks internals. */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {
    private final AppProperties props;

    private static ResponseEntity<ErrorBody> body(int status, String code, String message, List<ApiException.FieldIssue> details) {
        return ResponseEntity.status(status).body(ErrorBody.of(code, message, details));
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorBody> api(ApiException e) {
        return body(e.getStatus(), e.getCode(), e.getMessage(), e.getDetails());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorBody> validation(MethodArgumentNotValidException e) {
        List<ApiException.FieldIssue> details = e.getBindingResult().getAllErrors().stream()
                .map(err -> err instanceof FieldError f
                        ? new ApiException.FieldIssue(f.getField(), f.isBindingFailure() ? "Invalid value" : f.getDefaultMessage())
                        : new ApiException.FieldIssue(err.getObjectName(), err.getDefaultMessage()))
                .toList();
        return body(422, "VALIDATION_ERROR", details.getFirst().message(), details);
    }

    /** Wrong JSON types are a validation error on that field; broken JSON is a bad request. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorBody> unreadable(HttpMessageNotReadableException e) {
        if (e.getCause() instanceof DatabindException d && !d.getPath().isEmpty()) {
            String field = d.getPath().getLast().getPropertyName();
            return body(422, "VALIDATION_ERROR", "Invalid value", List.of(new ApiException.FieldIssue(field == null ? "body" : field, "Invalid value")));
        }
        return body(400, "BAD_REQUEST", "Malformed JSON body", null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ErrorBody> typeMismatch(MethodArgumentTypeMismatchException e) {
        return body(422, "VALIDATION_ERROR", "Invalid " + e.getName(), List.of(new ApiException.FieldIssue(e.getName(), "Invalid " + e.getName())));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorBody> tooLarge() {
        return body(413, "PAYLOAD_TOO_LARGE", "File is too large (max " + props.maxUploadMb() + " MB)", null);
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    ResponseEntity<ErrorBody> missingPart() {
        return body(400, "BAD_REQUEST", "Choose a receipt image (JPG or PNG)", null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ErrorBody> integrity(DataIntegrityViolationException e) {
        log.debug("Integrity violation", e);
        return body(409, "CONFLICT", "A record with these details already exists", null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorBody> noRoute(HttpServletRequest req) {
        return body(404, "NOT_FOUND", "Route not found: " + req.getMethod() + " " + req.getRequestURI(), null);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorBody> unknown(Exception e) {
        if (e instanceof ErrorResponse r && r.getStatusCode().is4xxClientError()) {
            return body(r.getStatusCode().value(), "BAD_REQUEST", "The request could not be processed", null);
        }
        log.error("Unhandled error", e);
        return body(500, "INTERNAL_ERROR", "Something went wrong. Please try again.", null);
    }
}
