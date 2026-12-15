package com.spendwise.common;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** Error envelope: { success: false, error: { code, message, details? } } */
public record ErrorBody(boolean success, Error error) {
    public record Error(String code, String message,
                        @JsonInclude(JsonInclude.Include.NON_NULL) List<ApiException.FieldIssue> details) {
    }

    public static ErrorBody of(String code, String message, List<ApiException.FieldIssue> details) {
        return new ErrorBody(false, new Error(code, message, details));
    }
}
