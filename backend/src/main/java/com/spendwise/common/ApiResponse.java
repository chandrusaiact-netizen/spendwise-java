package com.spendwise.common;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Success envelope: { success: true, data, meta?, message? } */
public record ApiResponse<T>(
        boolean success,
        T data,
        @JsonInclude(JsonInclude.Include.NON_NULL) Object meta,
        @JsonInclude(JsonInclude.Include.NON_NULL) String message) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, null);
    }

    public static <T> ApiResponse<T> ok(T data, String message) {
        return new ApiResponse<>(true, data, null, message);
    }

    public static <T> ApiResponse<T> withMeta(T data, Object meta) {
        return new ApiResponse<>(true, data, meta, null);
    }

    /** Body returned after a delete. */
    public record Deleted(String id) {
    }

    public static ApiResponse<Deleted> deleted(Long id, String message) {
        return ok(new Deleted(String.valueOf(id)), message);
    }

    public record PageMeta(int page, int limit, long total, long totalPages) {
        public static PageMeta of(int page, int limit, long total) {
            return new PageMeta(page, limit, total, Math.max(1, (total + limit - 1) / limit));
        }
    }
}
