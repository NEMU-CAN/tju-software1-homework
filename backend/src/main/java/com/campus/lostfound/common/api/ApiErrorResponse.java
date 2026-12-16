package com.campus.lostfound.common.api;

import java.util.List;

public record ApiErrorResponse(boolean success, ErrorBody error) {

    public static ApiErrorResponse of(String code, String message, String requestId) {
        return new ApiErrorResponse(false, new ErrorBody(code, message, List.of(), requestId));
    }

    public static ApiErrorResponse validation(String message, List<FieldErrorBody> fields, String requestId) {
        return new ApiErrorResponse(false, new ErrorBody("VALIDATION_ERROR", message, fields, requestId));
    }

    public record ErrorBody(String code, String message, List<FieldErrorBody> fieldErrors, String requestId) {
    }

    public record FieldErrorBody(String field, String message) {
    }
}
