package com.quickfetch.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Consistent response envelope for every endpoint (Section 39).
 * Success: { "success": true, "data": {...} }
 * Error:   { "success": false, "error": { "code": ..., "message": ... } }
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {
    private boolean success;
    private T data;
    private ErrorInfo error;

    public static <T> ApiResponse<T> ok(T data) {
        ApiResponse<T> r = new ApiResponse<>();
        r.success = true;
        r.data = data;
        return r;
    }

    public static <T> ApiResponse<T> error(AppErrorCode code, String message) {
        ApiResponse<T> r = new ApiResponse<>();
        r.success = false;
        r.error = ErrorInfo.of(code, message);
        return r;
    }

    // getters/setters for Jackson
    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }
    public T getData() { return data; }
    public void setData(T data) { this.data = data; }
    public ErrorInfo getError() { return error; }
    public void setError(ErrorInfo error) { this.error = error; }
}
