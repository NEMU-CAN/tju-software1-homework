package com.campus.lostfound.common.exception;

import org.springframework.http.HttpStatus;

public class BusinessRuleException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public BusinessRuleException(String code, String message, HttpStatus status) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public static BusinessRuleException conflict(String code, String message) {
        return new BusinessRuleException(code, message, HttpStatus.CONFLICT);
    }

    public static BusinessRuleException unprocessable(String code, String message) {
        return new BusinessRuleException(code, message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    public String code() {
        return code;
    }

    public HttpStatus status() {
        return status;
    }
}
