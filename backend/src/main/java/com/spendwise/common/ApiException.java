package com.spendwise.common;

import lombok.Getter;

import java.util.List;

/** An expected error with a safe message for the client. */
@Getter
public class ApiException extends RuntimeException {
    private final int status;
    private final String code;
    private final List<FieldIssue> details;

    public record FieldIssue(String field, String message) {
    }

    public ApiException(int status, String code, String message, List<FieldIssue> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details;
    }

    public static ApiException badRequest(String message) {
        return new ApiException(400, "BAD_REQUEST", message, null);
    }

    public static ApiException badRequest(String message, String field) {
        return new ApiException(400, "BAD_REQUEST", message, List.of(new FieldIssue(field, message)));
    }

    public static ApiException unauthorized(String message) {
        return new ApiException(401, "UNAUTHORIZED", message, null);
    }

    public static ApiException notFound(String message) {
        return new ApiException(404, "NOT_FOUND", message, null);
    }

    public static ApiException conflict(String message) {
        return new ApiException(409, "CONFLICT", message, null);
    }

    public static ApiException invalid(String field, String message) {
        return new ApiException(422, "VALIDATION_ERROR", message, List.of(new FieldIssue(field, message)));
    }
}
