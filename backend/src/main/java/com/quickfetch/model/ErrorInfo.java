package com.quickfetch.model;

/** Machine-readable code + human-readable message. Codes map to AppErrorCode. */
public record ErrorInfo(String code, String message) {
    public static ErrorInfo of(AppErrorCode c, String message) {
        return new ErrorInfo(c.code(), message);
    }
}
