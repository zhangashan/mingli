package com.foresight.exception;

public class ApiException extends RuntimeException {
    private final ErrorCode error;
    private final String field;

    public ApiException(ErrorCode error) { this(error, error.message, null); }
    public ApiException(ErrorCode error, String message) { this(error, message, null); }
    public ApiException(ErrorCode error, String message, String field) {
        super(message);
        this.error = error;
        this.field = field;
    }
    public static ApiException invalid(String field, String reason) {
        return new ApiException(ErrorCode.VALIDATION, reason, field);
    }
    public ErrorCode error() { return error; }
    public String field() { return field; }
}
