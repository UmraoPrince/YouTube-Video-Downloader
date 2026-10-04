package com.quickfetch.exception;

import com.quickfetch.model.ApiResponse;
import com.quickfetch.model.AppErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps every exception to a controlled ApiResponse with an appropriate HTTP status.
 * Stack traces and internal detail are logged, never returned (Section 30/31).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AppException.class)
    public org.springframework.http.ResponseEntity<ApiResponse<Void>> handleApp(AppException ex) {
        HttpStatus status = mapStatus(ex.getCode());
        // Log technical detail server-side; the client only sees code + friendly message.
        if (ex.getCause() != null) {
            log.warn("AppException code={} msg='{}' cause={}", ex.getCode().code(), ex.getMessage(),
                    ex.getCause().toString());
        } else {
            log.info("AppException code={} msg='{}'", ex.getCode().code(), ex.getMessage());
        }
        return org.springframework.http.ResponseEntity.status(status)
                .body(ApiResponse.error(ex.getCode(), ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public org.springframework.http.ResponseEntity<ApiResponse<Void>> handleUnknown(Exception ex) {
        log.error("Unhandled exception", ex);
        return org.springframework.http.ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error(AppErrorCode.INTERNAL_ERROR,
                        "Something went wrong on our side. Please try again."));
    }

    private HttpStatus mapStatus(AppErrorCode c) {
        return switch (c) {
            case INVALID_URL, FORMAT_UNAVAILABLE -> HttpStatus.BAD_REQUEST;
            case UNSUPPORTED_PLATFORM, CONTENT_UNAVAILABLE, PRIVATE_CONTENT,
                 DOWNLOAD_FAILED, PROCESSING_FAILED, FILE_VALIDATION_FAILED -> HttpStatus.UNPROCESSABLE_ENTITY;
            case PREMIUM_REQUIRED -> HttpStatus.FORBIDDEN;
            case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
            case TOO_MANY_ACTIVE_DOWNLOADS, SERVER_BUSY -> HttpStatus.SERVICE_UNAVAILABLE;
            case JOB_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case JOB_EXPIRED -> HttpStatus.GONE;
            case CANCELLED -> HttpStatus.CONFLICT;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
