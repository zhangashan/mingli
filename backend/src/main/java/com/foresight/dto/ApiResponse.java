package com.foresight.dto;

public record ApiResponse<T>(int code, String message, T data) {
    public static <T> ApiResponse<T> ok(T data) { return new ApiResponse<>(0, "ok", data); }
    public static ApiResponse<Void> ok() { return new ApiResponse<>(0, "ok", null); }
    public static ApiResponse<Object> fail(int code, String message, Object data) { return new ApiResponse<>(code, message, data); }
}
